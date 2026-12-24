package fun.wsss.web.attendance.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.permission.service.PermissionService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 考勤控制器
 *
 * <p>签到校验顺序：场次状态 → 时间窗口（服务端时间） → 二维码验签/签到码匹配 →
 * 唯一约束防重（重复签到返回"已签到"）。迟到判定：checkin_time > start_time + late_minutes。
 * 所有响应都带 serverTime（服务端当前时间）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("GMT+8");

    private final AttendanceSessionMapper sessionMapper;
    private final AttendanceRecordMapper recordMapper;
    private final PermissionService permissionService;
    private final MemberService memberService;
    private final MemberMapper memberMapper;
    private final UserService userService;
    private final fun.wsss.web.roster.mapper.StudentRosterMapper studentRosterMapper;
    private final fun.wsss.web.team.mapper.TeamMapper teamMapper;

    /** HMAC 密钥与 JWT 同源（环境变量 JWT_SECRET） */
    private final String jwtSecret;

    public AttendanceController(AttendanceSessionMapper sessionMapper,
                                AttendanceRecordMapper recordMapper,
                                PermissionService permissionService,
                                MemberService memberService,
                                MemberMapper memberMapper,
                                UserService userService,
                                fun.wsss.web.roster.mapper.StudentRosterMapper studentRosterMapper,
                                fun.wsss.web.team.mapper.TeamMapper teamMapper,
                                @Value("${jwt.secret}") String jwtSecret) {
        this.sessionMapper = sessionMapper;
        this.recordMapper = recordMapper;
        this.permissionService = permissionService;
        this.memberService = memberService;
        this.memberMapper = memberMapper;
        this.userService = userService;
        this.studentRosterMapper = studentRosterMapper;
        this.teamMapper = teamMapper;
        this.jwtSecret = jwtSecret;
    }

    private static String now() {
        return LocalDateTime.now(ZONE).format(TIME_FORMAT);
    }

    /**
     * 反查成员身份 [className, phone]：username=stu_{rosterId} → 花名册；回落 user.phone
     *
     * <p>v1.11：教师账号（user_kind=1）以前班级列为空，考勤名单里显示成「-」，
     * 看起来像数据缺失。现在直接返回「指导教师」。
     */
    private String[] resolveIdentity(Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            return new String[]{null, null};
        }
        String className = null;
        String phone = user.getPhone();
        String username = user.getUsername();
        if (username != null && username.startsWith("stu_")) {
            try {
                long rosterId = Long.parseLong(username.substring("stu_".length()));
                fun.wsss.web.roster.entity.StudentRoster roster = studentRosterMapper.selectById(rosterId);
                if (roster != null) {
                    if (roster.getClassName() != null) {
                        className = roster.getClassName();
                    }
                    if (roster.getPhone() != null) {
                        phone = roster.getPhone();
                    }
                }
            } catch (NumberFormatException ignore) {
                // 非标准 stu_ 前缀，忽略
            }
        } else if (user.getUserKind() != null && user.getUserKind() == 1) {
            className = "指导教师";
        }
        return new String[]{className, phone};
    }

    private static String fmt(Date date) {
        return date == null ? null : LocalDateTime.ofInstant(date.toInstant(), ZONE).format(TIME_FORMAT);
    }

    private static ResultVo forbidden() {
        return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
    }

    /**
     * 发起考勤场次（社长/指导教师/管理员）
     *
     * @param body   {teamId, title, minutes, lateMinutes?}
     * @param userId 当前用户
     * @return {id, code, qrToken, serverTime, expireTime}
     */
    @PostMapping("/session")
    public ResultVo createSession(@RequestBody Map<String, Object> body,
                                  @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        Long teamId = body.get("teamId") instanceof Number ? ((Number) body.get("teamId")).longValue() : null;
        String title = body.get("title") == null ? null : body.get("title").toString();
        Integer minutes = body.get("minutes") instanceof Number ? ((Number) body.get("minutes")).intValue() : null;
        Integer lateMinutes = body.get("lateMinutes") instanceof Number
                ? ((Number) body.get("lateMinutes")).intValue() : 0;
        if (teamId == null || minutes == null || minutes <= 0) {
            return ResultUtils.error("社团与有效时长不能为空");
        }
        if (!permissionService.isAttendanceManager(userId, teamId)) {
            return forbidden();
        }

        Date start = new Date();
        Date end = new Date(start.getTime() + minutes * 60_000L);

        AttendanceSession session = new AttendanceSession();
        session.setTeamId(teamId);
        session.setTitle(title);
        session.setCreatorId(userId);
        session.setStartTime(start);
        session.setEndTime(end);
        session.setLateMinutes(Math.max(lateMinutes, 0));
        session.setCode(randomCode());
        session.setStatus(1);
        session.setCreateTime(start);
        sessionMapper.insert(session);

        // 二维码 token：HMAC(sessionId|expireEpoch)，先拿自增ID再回填
        String qrToken = signQrToken(session.getId(), end.getTime() / 1000L);
        session.setQrToken(qrToken);
        sessionMapper.updateById(session);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", session.getId());
        data.put("code", session.getCode());
        data.put("qrToken", qrToken);
        data.put("serverTime", now());
        data.put("expireTime", fmt(end));
        return ResultUtils.success("发起成功", data);
    }

    /**
     * 场次详情 + 实时名单（应到成员、已签/未签）
     *
     * @param id     场次ID
     * @param userId 当前用户
     * @return 详情
     */
    @GetMapping("/session/{id}")
    public ResultVo sessionDetail(@PathVariable("id") Long id,
                                  @RequestAttribute(value = "userId", required = false) Long userId) {
        AttendanceSession session = sessionMapper.selectById(id);
        if (session == null) {
            return ResultUtils.error("场次不存在");
        }
        if (userId == null || !permissionService.isAttendanceManager(userId, session.getTeamId())) {
            return userId == null
                    ? ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED)
                    : forbidden();
        }

        List<AttendanceRecord> records = recordsOfSession(id);
        Map<Long, AttendanceRecord> byUser = records.stream()
                .collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));

        List<Map<String, Object>> members = new ArrayList<>();
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda()
                .eq(Member::getTeamId, session.getTeamId())
                .eq(Member::getStatus, 1)
                .orderByDesc(Member::getRole);
        Map<Long, String> nickNameCache = new HashMap<>();
        for (Member member : memberService.list(memberQuery)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("userId", member.getUserId());
            item.put("nickName", nickNameCache.computeIfAbsent(member.getUserId(),
                    uid -> {
                        User user = userService.getById(uid);
                        return user == null ? null : user.getNickname();
                    }));
            // v1.4：补充班级/手机号，便于场次报表精确识别（班级+姓名+手机号）
            String[] identity = resolveIdentity(member.getUserId());
            item.put("className", identity[0]);
            item.put("phone", identity[1]);
            item.put("role", member.getRole());
            AttendanceRecord record = byUser.get(member.getUserId());
            item.put("status", record == null ? null : record.getStatus());
            item.put("method", record == null ? null : record.getMethod());
            item.put("checkinTime", record == null ? null : fmt(record.getCheckinTime()));
            members.add(item);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", session.getId());
        data.put("teamId", session.getTeamId());
        data.put("title", session.getTitle());
        data.put("startTime", fmt(session.getStartTime()));
        data.put("endTime", fmt(session.getEndTime()));
        data.put("lateMinutes", session.getLateMinutes());
        data.put("code", session.getCode());
        data.put("status", session.getStatus());
        data.put("signed", records.size());
        data.put("serverTime", now());
        data.put("members", members);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 提前结束场次
     *
     * @param id     场次ID
     * @param userId 当前用户
     * @return 结果
     */
    @PutMapping("/session/{id}/close")
    public ResultVo closeSession(@PathVariable("id") Long id,
                                 @RequestAttribute(value = "userId", required = false) Long userId) {
        AttendanceSession session = sessionMapper.selectById(id);
        if (session == null) {
            return ResultUtils.error("场次不存在");
        }
        if (userId == null || !permissionService.isAttendanceManager(userId, session.getTeamId())) {
            return userId == null
                    ? ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED)
                    : forbidden();
        }
        session.setStatus(0);
        sessionMapper.updateById(session);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("serverTime", now());
        return ResultUtils.success("已结束", data);
    }

    /**
     * 学生签到（签到码 / 二维码）
     *
     * @param body   {code?} 或 {qrToken?}
     * @param userId 当前用户
     * @return {status, checkinTime, serverTime}
     */
    @PostMapping("/checkin")
    public ResultVo checkin(@RequestBody Map<String, String> body,
                            @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        String code = body == null ? null : body.get("code");
        String qrToken = body == null ? null : body.get("qrToken");

        AttendanceSession session;
        boolean byQr = qrToken != null && !qrToken.isBlank();
        if (byQr) {
            QueryWrapper<AttendanceSession> query = new QueryWrapper<>();
            query.lambda().eq(AttendanceSession::getQrToken, qrToken.trim()).last("LIMIT 1");
            session = sessionMapper.selectOne(query);
            if (session == null) {
                return ResultUtils.error("二维码无效");
            }
        } else if (code != null && !code.isBlank()) {
            QueryWrapper<AttendanceSession> query = new QueryWrapper<>();
            query.lambda().eq(AttendanceSession::getCode, code.trim()).last("LIMIT 1");
            session = sessionMapper.selectOne(query);
            if (session == null) {
                return ResultUtils.error("签到码错误");
            }
        } else {
            return ResultUtils.error("请提供签到码或二维码");
        }

        // 1. 场次状态
        if (session.getStatus() == null || session.getStatus() != 1) {
            return ResultUtils.error("该场次已结束", StatusCode.GONE);
        }
        // 2. 时间窗口（以服务端时间为准）
        Date now = new Date();
        if (now.before(session.getStartTime())) {
            return ResultUtils.error("签到尚未开始", StatusCode.GONE);
        }
        if (now.after(session.getEndTime())) {
            return ResultUtils.error("签到已结束", StatusCode.GONE);
        }
        // 3. 二维码验签：HMAC(sessionId|expireEpoch)
        long expireEpoch = session.getEndTime().getTime() / 1000L;
        if (byQr) {
            if (expireEpoch < now.getTime() / 1000L) {
                return ResultUtils.error("二维码已过期", StatusCode.GONE);
            }
            if (!signQrToken(session.getId(), expireEpoch).equals(qrToken.trim())) {
                return ResultUtils.error("二维码无效");
            }
        }

        // v2.1.2 S-01：签到人必须是该社团在册成员，且入团时间不晚于场次开始时间
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda()
                .eq(Member::getTeamId, session.getTeamId())
                .eq(Member::getUserId, userId)
                .eq(Member::getStatus, 1);
        Member member = memberMapper.selectOne(memberQuery);
        if (member == null) {
            return ResultUtils.error("你还不是该社团成员，无法签到", StatusCode.FORBIDDEN);
        }
        if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
            return ResultUtils.error("入团时间晚于本场次开始时间，无法签到", StatusCode.FORBIDDEN);
        }

        // 4. 迟到判定 + 一人一签（唯一约束防重）
        boolean late = now.getTime() > session.getStartTime().getTime()
                + (session.getLateMinutes() == null ? 0 : session.getLateMinutes()) * 60_000L;
        AttendanceRecord record = new AttendanceRecord();
        record.setSessionId(session.getId());
        record.setUserId(userId);
        record.setStatus(late ? 2 : 1);
        record.setMethod(byQr ? "qr" : "code");
        record.setCheckinTime(now);
        record.setCreateTime(now);
        try {
            recordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            return ResultUtils.error("已签到");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", record.getStatus());
        data.put("checkinTime", fmt(now));
        data.put("serverTime", now());
        return ResultUtils.success("签到成功", data);
    }

    /**
     * 手动点名 / 补签（管理该社团者）
     *
     * <p>只能修改<b>已存在</b>的签到记录（即学生已签过到）。给未签到的人补记录
     * 请用 {@code POST /api/attendance/session/{id}/manual}。
     *
     * @param id     签到记录ID（已存在的记录）
     * @param body   {status?} 1-出勤 2-迟到
     * @param userId 当前用户
     * @return 结果
     */
    @PutMapping("/record/{id}/manual")
    public ResultVo manualCheckin(@PathVariable("id") Long id,
                                  @RequestBody(required = false) Map<String, Integer> body,
                                  @RequestAttribute(value = "userId", required = false) Long userId) {
        AttendanceRecord record = recordMapper.selectById(id);
        if (record == null) {
            return ResultUtils.error("签到记录不存在");
        }
        AttendanceSession session = sessionMapper.selectById(record.getSessionId());
        if (session == null) {
            return ResultUtils.error("场次不存在");
        }
        if (userId == null || !permissionService.isAttendanceManager(userId, session.getTeamId())) {
            return userId == null
                    ? ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED)
                    : forbidden();
        }
        // v2.1.2 S-02：已结束场次不允许补签/改点名
        if (session.getStatus() == null || session.getStatus() != 1) {
            return ResultUtils.error("该场次已结束，不能修改点名结果", StatusCode.GONE);
        }
        Integer status = body == null ? null : body.get("status");
        if (status == null) {
            status = 1;
        }
        if (status != 1 && status != 2 && status != 3) {
            return ResultUtils.error("状态只能是 1（出勤）/ 2（迟到）/ 3（请假）");
        }
        record.setStatus(status);
        record.setMethod("manual");
        if (record.getCheckinTime() == null) {
            record.setCheckinTime(new Date());
        }
        recordMapper.updateById(record);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", record.getStatus());
        data.put("checkinTime", fmt(record.getCheckinTime()));
        data.put("serverTime", now());
        return ResultUtils.success("操作成功", data);
    }

    /**
     * 手动点名：为社团成员新建一条签到记录（v1.8）
     *
     * <p>网页管理端与手机端都可以用这个接口：
     * 管理员在场次页面直接点名谁出勤/迟到/请假，不必等学生自己扫码。
     * 已有记录则改为更新（等价于 PUT /record/{id}/manual）。
     *
     * @param id     场次ID
     * @param body   {userId, status} status: 1-出勤 2-迟到 3-请假
     * @param userId 当前用户
     * @return 结果
     */
    @PostMapping("/session/{id}/manual")
    public ResultVo manualMark(@PathVariable("id") Long id,
                               @RequestBody Map<String, Object> body,
                               @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        AttendanceSession session = sessionMapper.selectById(id);
        if (session == null) {
            return ResultUtils.error("场次不存在");
        }
        if (!permissionService.isAttendanceManager(userId, session.getTeamId())) {
            return forbidden();
        }
        // v2.1.2 S-02：已结束场次不允许补签/改点名
        if (session.getStatus() == null || session.getStatus() != 1) {
            return ResultUtils.error("该场次已结束，不能修改点名结果", StatusCode.GONE);
        }
        Long targetUserId = toLong(body == null ? null : body.get("userId"));
        if (targetUserId == null) {
            return ResultUtils.error("请选择要标记的成员");
        }
        Integer status = toInt(body == null ? null : body.get("status"));
        if (status == null) {
            status = 1;
        }
        if (status != 1 && status != 2 && status != 3) {
            return ResultUtils.error("状态只能是 1（出勤）/ 2（迟到）/ 3（请假）");
        }
        // 只能点名本社团的在册成员
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda()
                .eq(Member::getTeamId, session.getTeamId())
                .eq(Member::getUserId, targetUserId)
                .eq(Member::getStatus, 1);
        if (memberMapper.selectCount(memberQuery) == 0) {
            return ResultUtils.error("该成员不在本社团中");
        }

        Date nowDate = new Date();
        AttendanceRecord record = recordMapper.selectOne(new QueryWrapper<AttendanceRecord>()
                .lambda().eq(AttendanceRecord::getSessionId, id)
                .eq(AttendanceRecord::getUserId, targetUserId)
                .last("LIMIT 1"));
        boolean created = record == null;
        if (created) {
            record = new AttendanceRecord();
            record.setSessionId(id);
            record.setUserId(targetUserId);
            record.setCreateTime(nowDate);
        }
        record.setStatus(status);
        record.setMethod("manual");
        if (record.getCheckinTime() == null) {
            record.setCheckinTime(nowDate);
        }
        try {
            if (created) {
                recordMapper.insert(record);
            } else {
                recordMapper.updateById(record);
            }
        } catch (DuplicateKeyException e) {
            return ResultUtils.error("该成员已签到");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("recordId", record.getId());
        data.put("userId", targetUserId);
        data.put("status", record.getStatus());
        data.put("created", created);
        data.put("checkinTime", fmt(record.getCheckinTime()));
        data.put("serverTime", now());
        return ResultUtils.success(created ? "已标记" : "已更新", data);
    }

    private Long toLong(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer toInt(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 我的签到记录（分页，含场次标题）
     *
     * @param userId 当前用户
     * @return 分页记录
     */
    @GetMapping("/my")
    public ResultVo my(@RequestParam(defaultValue = "1") Integer currentPage,
                       @RequestParam(defaultValue = "10") Integer pageSize,
                       @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        Page<AttendanceRecord> page = new Page<>(currentPage, pageSize);
        QueryWrapper<AttendanceRecord> query = new QueryWrapper<>();
        query.lambda().eq(AttendanceRecord::getUserId, userId).orderByDesc(AttendanceRecord::getId);
        IPage<AttendanceRecord> records = recordMapper.selectPage(page, query);

        List<Map<String, Object>> list = new ArrayList<>();
        for (AttendanceRecord record : records.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", record.getId());
            item.put("sessionId", record.getSessionId());
            item.put("status", record.getStatus());
            item.put("method", record.getMethod());
            item.put("checkinTime", record.getCheckinTime() == null
                    ? null : fmt(record.getCheckinTime()));
            AttendanceSession session = sessionMapper.selectById(record.getSessionId());
            item.put("title", session == null ? null : session.getTitle());
            item.put("teamId", session == null ? null : session.getTeamId());
            list.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", records.getTotal());
        data.put("currentPage", records.getCurrent());
        data.put("size", records.getSize());
        data.put("records", list);
        data.put("serverTime", now());
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 跨社团场次列表（v1.10）
     *
     * <p>后台「考勤管理」默认展示全部社团正在进行的场次，也可以勾选多个社团一起看。
     * 管理员不限范围；社长 / 指导教师只能看到自己管理的社团。
     *
     * @param teamIds     社团ID，逗号分隔（空表示全部）
     * @param status      1-进行中 0-已结束，空表示全部
     * @param currentPage 页码
     * @param pageSize    每页条数
     * @param userId      当前用户
     * @param isAdmin     是否管理员
     * @return 分页场次（带社团名称）
     */
    @GetMapping("/sessions")
    public ResultVo sessions(@RequestParam(required = false) String teamIds,
                             @RequestParam(required = false) Integer status,
                             @RequestParam(defaultValue = "1") Integer currentPage,
                             @RequestParam(defaultValue = "50") Integer pageSize,
                             @RequestAttribute(value = "userId", required = false) Long userId,
                             @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }

        List<Long> wanted = new ArrayList<>();
        if (teamIds != null && !teamIds.isBlank()) {
            for (String part : teamIds.split(",")) {
                try {
                    wanted.add(Long.parseLong(part.trim()));
                } catch (NumberFormatException ignore) {
                    // 忽略非法ID
                }
            }
        }

        boolean admin = isAdmin != null && isAdmin == 1;
        if (!admin) {
            // 非管理员：限定在自己管理的社团内
            QueryWrapper<Member> managed = new QueryWrapper<>();
            managed.lambda()
                    .eq(Member::getUserId, userId)
                    .eq(Member::getStatus, 1)
                    .in(Member::getRole, 2, 3);
            List<Long> managedIds = memberService.list(managed).stream()
                    .map(Member::getTeamId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
            if (managedIds.isEmpty()) {
                return ResultUtils.success("查询成功", emptyPage(currentPage, pageSize));
            }
            wanted = wanted.isEmpty()
                    ? managedIds
                    : wanted.stream().filter(managedIds::contains).collect(Collectors.toList());
            if (wanted.isEmpty()) {
                return ResultUtils.success("查询成功", emptyPage(currentPage, pageSize));
            }
        }

        Page<AttendanceSession> page = new Page<>(currentPage, pageSize);
        QueryWrapper<AttendanceSession> query = new QueryWrapper<>();
        query.lambda()
                .in(!wanted.isEmpty(), AttendanceSession::getTeamId, wanted)
                .eq(status != null, AttendanceSession::getStatus, status)
                .orderByDesc(AttendanceSession::getId);
        IPage<AttendanceSession> sessions = sessionMapper.selectPage(page, query);

        Map<Long, String> teamNames = new HashMap<>();
        if (!sessions.getRecords().isEmpty()) {
            List<Long> ids = sessions.getRecords().stream()
                    .map(AttendanceSession::getTeamId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
            if (!ids.isEmpty()) {
                QueryWrapper<fun.wsss.web.team.entity.Team> teamQuery = new QueryWrapper<>();
                teamQuery.lambda().in(fun.wsss.web.team.entity.Team::getId, ids);
                for (fun.wsss.web.team.entity.Team team : teamMapper.selectList(teamQuery)) {
                    teamNames.put(team.getId(), team.getName());
                }
            }
        }

        List<Map<String, Object>> list = new ArrayList<>();
        for (AttendanceSession session : sessions.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", session.getId());
            item.put("teamId", session.getTeamId());
            item.put("teamName", teamNames.getOrDefault(session.getTeamId(), "已删除社团"));
            item.put("title", session.getTitle());
            item.put("startTime", fmt(session.getStartTime()));
            item.put("endTime", fmt(session.getEndTime()));
            item.put("status", session.getStatus());
            item.put("signed", recordMapper.selectCount(new QueryWrapper<AttendanceRecord>()
                    .lambda().eq(AttendanceRecord::getSessionId, session.getId())));
            list.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", sessions.getTotal());
        data.put("currentPage", sessions.getCurrent());
        data.put("size", sessions.getSize());
        data.put("records", list);
        data.put("serverTime", now());
        return ResultUtils.success("查询成功", data);
    }

    private Map<String, Object> emptyPage(Integer currentPage, Integer pageSize) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", 0);
        data.put("currentPage", currentPage);
        data.put("size", pageSize);
        data.put("records", new ArrayList<>());
        data.put("serverTime", now());
        return data;
    }

    /**
     * 社团历史场次列表（管理该社团者）
     *
     * @param teamId 社团ID
     * @param userId 当前用户
     * @return 分页场次
     */
    @GetMapping("/team/{teamId}/sessions")
    public ResultVo teamSessions(@PathVariable("teamId") Long teamId,
                                 @RequestParam(defaultValue = "1") Integer currentPage,
                                 @RequestParam(defaultValue = "10") Integer pageSize,
                                 @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        if (!permissionService.isClubManager(userId, teamId)) {
            return forbidden();
        }
        Page<AttendanceSession> page = new Page<>(currentPage, pageSize);
        QueryWrapper<AttendanceSession> query = new QueryWrapper<>();
        query.lambda().eq(AttendanceSession::getTeamId, teamId).orderByDesc(AttendanceSession::getId);
        IPage<AttendanceSession> sessions = sessionMapper.selectPage(page, query);

        List<Map<String, Object>> list = new ArrayList<>();
        for (AttendanceSession session : sessions.getRecords()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", session.getId());
            item.put("title", session.getTitle());
            item.put("startTime", fmt(session.getStartTime()));
            item.put("endTime", fmt(session.getEndTime()));
            item.put("status", session.getStatus());
            item.put("signed", recordMapper.selectCount(new QueryWrapper<AttendanceRecord>()
                    .lambda().eq(AttendanceRecord::getSessionId, session.getId())));
            list.add(item);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", sessions.getTotal());
        data.put("currentPage", sessions.getCurrent());
        data.put("size", sessions.getSize());
        data.put("records", list);
        data.put("serverTime", now());
        return ResultUtils.success("查询成功", data);
    }

    private List<AttendanceRecord> recordsOfSession(Long sessionId) {
        QueryWrapper<AttendanceRecord> query = new QueryWrapper<>();
        query.lambda().eq(AttendanceRecord::getSessionId, sessionId);
        return recordMapper.selectList(query);
    }

    private String randomCode() {
        // 6 位数字签到码，避免与历史场次冲突
        for (int i = 0; i < 10; i++) {
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            QueryWrapper<AttendanceSession> query = new QueryWrapper<>();
            query.lambda().eq(AttendanceSession::getCode, code);
            if (sessionMapper.selectCount(query) == 0) {
                return code;
            }
        }
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    /**
     * 二维码 token：HMAC-SHA256 hex，key=JWT_SECRET，payload=sessionId+"|"+expireEpoch
     */
    private String signQrToken(Long sessionId, long expireEpoch) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal((sessionId + "|" + expireEpoch).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("二维码签名失败", e);
        }
    }
}
