package fun.wsss.web.report.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.leave.entity.LeaveRequest;
import fun.wsss.web.leave.mapper.LeaveRequestMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.report.entity.AttendanceReport;
import fun.wsss.web.report.entity.AttendanceReportItem;
import fun.wsss.web.report.mapper.AttendanceReportItemMapper;
import fun.wsss.web.report.mapper.AttendanceReportMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 考勤报表服务
 *
 * <p>统计口径：对每个社团、每个成员统计周期内
 * 应到（加入期间 status=1，join_time 不晚于场次开始的场次数）、
 * 实到/迟到（按 attendance_record status，1 出勤 / 2 迟到）、
 * 缺勤（无签到记录且无通过的请假）、
 * 请假（leave_request 通过且与场次时间重叠）。
 * 同社团同周期重复生成时先删旧快照。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Service
public class ReportService {

    private final AttendanceSessionMapper sessionMapper;
    private final AttendanceRecordMapper recordMapper;
    private final LeaveRequestMapper leaveRequestMapper;
    private final MemberService memberService;
    private final UserService userService;
    private final StudentRosterMapper studentRosterMapper;
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final fun.wsss.web.team.service.TeamService teamService;

    public ReportService(AttendanceSessionMapper sessionMapper,
                         AttendanceRecordMapper recordMapper,
                         LeaveRequestMapper leaveRequestMapper,
                         MemberService memberService,
                         UserService userService,
                         StudentRosterMapper studentRosterMapper,
                         AttendanceReportMapper reportMapper,
                         AttendanceReportItemMapper reportItemMapper,
                         fun.wsss.web.team.service.TeamService teamService) {
        this.sessionMapper = sessionMapper;
        this.recordMapper = recordMapper;
        this.leaveRequestMapper = leaveRequestMapper;
        this.memberService = memberService;
        this.userService = userService;
        this.studentRosterMapper = studentRosterMapper;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.teamService = teamService;
    }

    /**
     * 为时间范围内的全部社团生成报表快照
     *
     * @param from       周期开始（含）
     * @param to         周期结束（含）
     * @param periodType 周期类型（daily/weekly/monthly/custom）
     * @return 生成结果 {generated, teams:[{teamId, sessions, members}]}
     */
    public Map<String, Object> generate(Date from, Date to, String periodType) {
        return generate(from, to, periodType, null);
    }

    /**
     * 为时间范围内的社团生成报表快照（可限定单个社团，v1.6 手动生成用）
     *
     * @param from       周期开始（含）
     * @param to         周期结束（含）
     * @param periodType 周期类型（daily/weekly/monthly/custom）
     * @param onlyTeamId 只生成该社团（null 表示全部社团）
     * @return 生成结果 {generated, skipped, teams:[{teamId, sessions, members}]}
     */
    public Map<String, Object> generate(Date from, Date to, String periodType, Long onlyTeamId) {
        List<Long> teamIds;
        if (onlyTeamId != null) {
            teamIds = List.of(onlyTeamId);
        } else {
            // 找出周期内有场次的社团
            QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
            sessionQuery.select("DISTINCT team_id")
                    .ge("start_time", from)
                    .le("start_time", to);
            teamIds = sessionMapper.selectObjs(sessionQuery).stream()
                    .map(obj -> ((Number) obj).longValue())
                    .collect(Collectors.toList());
        }

        List<Map<String, Object>> teams = new ArrayList<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        for (Long teamId : teamIds) {
            Map<String, Object> item = generateTeam(teamId, from, to, periodType);
            if (item == null) {
                Map<String, Object> empty = new LinkedHashMap<>();
                empty.put("teamId", teamId);
                empty.put("reason", "周期内没有考勤场次");
                skipped.add(empty);
            } else {
                teams.add(item);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generated", teams.size());
        result.put("teams", teams);
        result.put("skipped", skipped);
        return result;
    }

    /**
     * 手动调取数据（预览，不落库）
     *
     * <p>按选定时间段统计每个社团的场次、成员、应到/实到/迟到/缺勤/请假，
     * 供后台在生成报表前先核对数据；口径与正式生成完全一致。
     *
     * @param from     周期开始（含）
     * @param to       周期结束（含）
     * @param onlyTeam 只统计该社团（null 表示全部社团）
     * @return 每个社团一行的统计
     */
    public List<Map<String, Object>> preview(Date from, Date to, Long onlyTeam) {
        return preview(from, to, onlyTeam, null);
    }

    /**
     * v2.1.2 S-04：带社团数据范围限制的预览。
     *
     * @param allowedTeams 可见社团集合；null 表示管理员可见全部
     */
    public List<Map<String, Object>> preview(Date from, Date to, Long onlyTeam, Set<Long> allowedTeams) {
        List<Long> teamIds;
        if (onlyTeam != null) {
            teamIds = allowedTeams != null && !allowedTeams.contains(onlyTeam)
                    ? List.of() : List.of(onlyTeam);
        } else {
            QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
            sessionQuery.select("DISTINCT team_id")
                    .ge("start_time", from)
                    .le("start_time", to);
            teamIds = sessionMapper.selectObjs(sessionQuery).stream()
                    .map(obj -> ((Number) obj).longValue())
                    .filter(id -> allowedTeams == null || allowedTeams.contains(id))
                    .collect(Collectors.toList());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Long teamId : teamIds) {
            Map<String, Object> row = summarize(teamId, from, to);
            if (row != null) {
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * 单社团统计（不落库）
     *
     * @return {teamId, teamName, sessions, members, shouldAttend, attended, late, absent, leave, rate}
     */
    public Map<String, Object> summarize(Long teamId, Date from, Date to) {
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);

        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);

        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, List<AttendanceRecord>> recordsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
            recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
            recordsBySession = recordMapper.selectList(recordQuery).stream()
                    .collect(Collectors.groupingBy(AttendanceRecord::getSessionId));
        }

        int should = 0;
        int attended = 0;
        int late = 0;
        int absent = 0;
        int leave = 0;
        for (AttendanceSession session : sessions) {
            Map<Long, AttendanceRecord> byUser = recordsBySession.getOrDefault(session.getId(), List.of())
                    .stream().collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));
            for (Member member : members) {
                if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                should++;
                AttendanceRecord record = byUser.get(member.getUserId());
                if (record != null) {
                    // v1.8：手动标的状态 3 是「请假」，不能计入出勤
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        leave++;
                        continue;
                    }
                    attended++;
                    if (recordStatus != null && recordStatus == 2) {
                        late++;
                    }
                } else if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    leave++;
                } else {
                    absent++;
                }
            }
        }

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("teamId", teamId);
        row.put("teamName", teamName(teamId));
        row.put("sessions", sessions.size());
        row.put("members", members.size());
        row.put("shouldAttend", should);
        row.put("attended", attended);
        row.put("late", late);
        row.put("absent", absent);
        row.put("leave", leave);
        row.put("rate", should == 0 ? 0.0
                : BigDecimal.valueOf(attended * 100.0 / should).setScale(1, RoundingMode.HALF_UP).doubleValue());
        return row;
    }

    /**
     * 社团名称（v1.8：报表里显示社团名而不只是 ID）
     */
    private String teamName(Long teamId) {
        if (teamId == null) {
            return null;
        }
        return teamNameCache.computeIfAbsent(teamId, id -> {
            fun.wsss.web.team.entity.Team team = teamService.getById(id);
            return team == null ? ("社团 " + id) : team.getName();
        });
    }

    /** 社团名缓存（一次请求内复用，避免逐行查库） */
    private final Map<Long, String> teamNameCache = new HashMap<>();

    /**
     * 逐人明细（v1.8）：精确到人名的考勤情况
     *
     * @param teamId   社团ID
     * @param from     周期开始
     * @param to       周期结束
     * @return 每成员一行 {userId, nickName, className, phone, shouldAttend, attended, absent, late, leave, rate}
     */
    public List<Map<String, Object>> memberDetails(Long teamId, Date from, Date to) {
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to)
                .orderByAsc(AttendanceSession::getStartTime);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);

        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);

        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, List<AttendanceRecord>> recordsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
            recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
            recordsBySession = recordMapper.selectList(recordQuery).stream()
                    .collect(Collectors.groupingBy(AttendanceRecord::getSessionId));
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        Map<Long, String> names = new HashMap<>();
        for (Member member : members) {
            int should = 0;
            int attended = 0;
            int absent = 0;
            int late = 0;
            int leave = 0;
            for (AttendanceSession session : sessions) {
                if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                should++;
                Map<Long, AttendanceRecord> byUser = recordsBySession.getOrDefault(session.getId(), List.of())
                        .stream().collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));
                AttendanceRecord record = byUser.get(member.getUserId());
                if (record != null) {
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        leave++;
                        continue;
                    }
                    attended++;
                    if (recordStatus != null && recordStatus == 2) {
                        late++;
                    }
                } else if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    leave++;
                } else {
                    absent++;
                }
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", member.getUserId());
            row.put("nickName", resolveNickName(member.getUserId(), names));
            String[] identity = resolveIdentity(member.getUserId());
            row.put("className", identity[0]);
            row.put("phone", identity[1]);
            row.put("role", member.getRole());
            row.put("shouldAttend", should);
            row.put("attended", attended);
            row.put("absent", absent);
            row.put("late", late);
            row.put("leave", leave);
            row.put("rate", should == 0 ? 0.0
                    : BigDecimal.valueOf(attended * 100.0 / should).setScale(1, RoundingMode.HALF_UP).doubleValue());
            rows.add(row);
        }
        return rows;
    }

    /**
     * 场次逐人明细（v1.11）：精确到「某年某月某天某时某场考勤、某个人」的出勤情况
     *
     * <p>这是报表导出的核心数据。上两层（社团汇总 / 成员汇总）回答「这个社团、
     * 这个人一共来了几次」，但学生会真正要对账的是「11 月 20 日晚上 7 点那次活动，
     * 张三到底来没来、几点签的到」。缺了这一层，报表只能看总数，没法申诉和追责。
     *
     * @param teamId 社团ID
     * @param from   周期开始（含）
     * @param to     周期结束（含）
     * @return 每场每人一行：
     * {sessionId, sessionTitle, startTime, endTime, teamId, teamName,
     *  userId, nickName, className, phone, role, status, statusText,
     *  checkinTime, method, methodText}
     */
    public List<Map<String, Object>> sessionDetails(Long teamId, Date from, Date to) {
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to)
                .orderByAsc(AttendanceSession::getStartTime);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);
        if (sessions.isEmpty()) {
            return new ArrayList<>();
        }

        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);
        if (members.isEmpty()) {
            return new ArrayList<>();
        }

        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, List<AttendanceRecord>> recordsBySession;
        QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
        recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
        recordsBySession = recordMapper.selectList(recordQuery).stream()
                .collect(Collectors.groupingBy(AttendanceRecord::getSessionId));

        Map<Long, String> names = new HashMap<>();
        Map<Long, String[]> identityCache = new HashMap<>();
        String teamName = teamName(teamId);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (AttendanceSession session : sessions) {
            Map<Long, AttendanceRecord> byUser = recordsBySession.getOrDefault(session.getId(), List.of())
                    .stream().collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));
            for (Member member : members) {
                // 场次开始时还没入社的人不算这一场（与汇总口径保持一致）
                if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                AttendanceRecord record = byUser.get(member.getUserId());
                int status;
                String statusText;
                if (record != null) {
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        status = 4;
                        statusText = "请假";
                    } else if (recordStatus != null && recordStatus == 2) {
                        status = 2;
                        statusText = "迟到";
                    } else {
                        status = 1;
                        statusText = "出勤";
                    }
                } else if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    status = 4;
                    statusText = "请假";
                } else {
                    status = 3;
                    statusText = "缺勤";
                }

                String[] identity = identityCache.computeIfAbsent(member.getUserId(), this::resolveIdentity);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("sessionId", session.getId());
                row.put("sessionTitle", session.getTitle());
                row.put("startTime", fmtDateTime(session.getStartTime()));
                row.put("endTime", fmtDateTime(session.getEndTime()));
                row.put("teamId", teamId);
                row.put("teamName", teamName);
                row.put("userId", member.getUserId());
                row.put("nickName", resolveNickName(member.getUserId(), names));
                row.put("className", identity[0]);
                row.put("phone", identity[1]);
                row.put("role", member.getRole());
                row.put("status", status);
                row.put("statusText", statusText);
                row.put("checkinTime", record == null ? null : fmtDateTime(record.getCheckinTime()));
                row.put("method", record == null ? null : record.getMethod());
                row.put("methodText", methodText(record == null ? null : record.getMethod()));
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * 签到方式中文名
     *
     * @param method code / qr / manual
     * @return 中文说明
     */
    public static String methodText(String method) {
        if (method == null || method.isBlank()) {
            return "";
        }
        switch (method.trim()) {
            case "code":
                return "签到码";
            case "qr":
                return "扫码";
            case "manual":
                return "手动补签";
            default:
                return method;
        }
    }

    /**
     * 角色中文名（0 普通成员 / 2 社长 / 3 指导教师）
     *
     * @param role 角色码
     * @return 中文说明
     */
    public static String roleText(Integer role) {
        if (role == null) {
            return "普通成员";
        }
        if (role == 2) {
            return "社长";
        }
        if (role == 3) {
            return "指导教师";
        }
        return "普通成员";
    }

    /** 时间格式化（yyyy-MM-dd HH:mm:ss，GMT+8） */
    private static String fmtDateTime(Date date) {
        if (date == null) {
            return null;
        }
        return java.time.LocalDateTime.ofInstant(date.toInstant(), java.time.ZoneId.of("GMT+8"))
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    /**
     * 个人考勤档案（v1.11）：学生来申诉「我明明来了」时，按姓名/手机号/班级一次翻出他所有记录
     *
     * <p>落地场景：学期末评优、社团警告、学生找上门说被记缺勤。以前只能一场一场点开看，
     * 现在输个名字就能拿到「哪一场、几点签的、怎么签的、谁记的」。
     *
     * @param keyword 姓名 / 手机号 / 班级 关键字（模糊匹配）
     * @param from    开始时间
     * @param to      结束时间
     * @param limit   最多返回条数（默认 500，防止一次拉爆）
     * @return {persons:[{userId, nickName, className, phone}], records:[场次逐人明细]}
     */
    public Map<String, Object> personProfile(String keyword, Date from, Date to, int limit) {
        return personProfile(keyword, from, to, limit, null);
    }

    /**
     * v1.14 P1-04：带社团数据范围限制的重载。
     *
     * @param allowedTeamIds 可见社团集合；null 表示管理员可见全部
     */
    public Map<String, Object> personProfile(String keyword, Date from, Date to, int limit,
                                             Set<Long> allowedTeamIds) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> persons = new ArrayList<>();
        List<Map<String, Object>> records = new ArrayList<>();
        result.put("persons", persons);
        result.put("records", records);

        String key = keyword == null ? "" : keyword.trim();
        if (key.isEmpty()) {
            return result;
        }

        // 1) 先按姓名/手机号在用户表里定位候选人，再用花名册补班级
        QueryWrapper<User> userQuery = new QueryWrapper<>();
        userQuery.lambda()
                .and(w -> w.like(User::getNickname, key).or().like(User::getPhone, key))
                .last("LIMIT " + Math.max(1, Math.min(limit, 200)));
        List<User> users = userService.list(userQuery);

        // 2) 关键字也可能是班级：从花名册里按班级捞出学生账号
        QueryWrapper<StudentRoster> rosterQuery = new QueryWrapper<>();
        rosterQuery.lambda().like(StudentRoster::getClassName, key)
                .last("LIMIT " + Math.max(1, Math.min(limit, 200)));
        List<StudentRoster> rosters = studentRosterMapper.selectList(rosterQuery);
        if (!rosters.isEmpty()) {
            List<String> usernames = rosters.stream()
                    .map(r -> "stu_" + r.getId())
                    .collect(Collectors.toList());
            QueryWrapper<User> byUsername = new QueryWrapper<>();
            byUsername.lambda().in(User::getUsername, usernames);
            users.addAll(userService.list(byUsername));
        }
        if (users.isEmpty()) {
            return result;
        }

        Map<Long, User> uniqueUsers = new LinkedHashMap<>();
        for (User user : users) {
            uniqueUsers.put(user.getUserId(), user);
        }

        // 3) 这些人在哪些社团里（在册成员）——只统计他们真正参与的社团场次，不串到别人社团
        List<Long> userIds = new ArrayList<>(uniqueUsers.keySet());
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().in(Member::getUserId, userIds).eq(Member::getStatus, 1);
        if (allowedTeamIds != null) {
            if (allowedTeamIds.isEmpty()) {
                result.put("summary", new LinkedHashMap<String, Object>());
                return result;
            }
            // v1.14 P1-04：非管理员只能看自己管理的社团，member / 场次 / 请假都按此收窄。
            memberQuery.lambda().in(Member::getTeamId, allowedTeamIds);
        }
        List<Member> memberships = memberService.list(memberQuery);
        if (allowedTeamIds != null) {
            memberships = memberships.stream()
                    .filter(m -> m.getTeamId() != null && allowedTeamIds.contains(m.getTeamId()))
                    .collect(Collectors.toList());
            Set<Long> visibleUserIds = memberships.stream()
                    .map(Member::getUserId).collect(Collectors.toSet());
            uniqueUsers.keySet().retainAll(visibleUserIds);
            if (uniqueUsers.isEmpty()) {
                result.put("summary", new LinkedHashMap<String, Object>());
                return result;
            }
            userIds = new ArrayList<>(uniqueUsers.keySet());
        }

        Map<Long, String[]> identityCache = new HashMap<>();
        Map<Long, String> nameCache = new HashMap<>();
        for (User user : uniqueUsers.values()) {
            String[] identity = identityCache.computeIfAbsent(user.getUserId(), this::resolveIdentity);
            Map<String, Object> person = new LinkedHashMap<>();
            person.put("userId", user.getUserId());
            person.put("nickName", resolveNickName(user.getUserId(), nameCache));
            person.put("className", identity[0]);
            person.put("phone", identity[1]);
            persons.add(person);
        }
        if (memberships.isEmpty()) {
            result.put("summary", new LinkedHashMap<String, Object>());
            return result;
        }

        Map<Long, List<Member>> memberOf = new HashMap<>();
        for (Member member : memberships) {
            memberOf.computeIfAbsent(member.getUserId(), k -> new ArrayList<>()).add(member);
        }
        Set<Long> teamIds = memberships.stream().map(Member::getTeamId).collect(Collectors.toSet());

        // 4) 区间内这些社团的全部场次（缺勤也要列出来，不能只列有签到记录的）
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .in(AttendanceSession::getTeamId, teamIds)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to)
                .orderByDesc(AttendanceSession::getStartTime);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);
        if (sessions.isEmpty()) {
            result.put("summary", new LinkedHashMap<String, Object>());
            return result;
        }

        // 5) 已批准的请假单，用来把「没签到但请过假」判成请假而不是缺勤
        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .in(LeaveRequest::getTeamId, teamIds)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        // 6) 签到记录按「场次 → 人」建索引
        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, Map<Long, AttendanceRecord>> bySession = new HashMap<>();
        QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
        recordQuery.lambda()
                .in(AttendanceRecord::getSessionId, sessionIds)
                .in(AttendanceRecord::getUserId, userIds);
        for (AttendanceRecord record : recordMapper.selectList(recordQuery)) {
            bySession.computeIfAbsent(record.getSessionId(), k -> new HashMap<>())
                    .put(record.getUserId(), record);
        }

        // 7) 逐人 × 逐场次铺平，口径与场次明细完全一致
        int shouldAttend = 0;
        int attended = 0;
        int late = 0;
        int absent = 0;
        int leave = 0;
        Map<Long, String> teamNameCache = new HashMap<>();
        for (User user : uniqueUsers.values()) {
            List<Member> mine = memberOf.get(user.getUserId());
            if (mine == null || mine.isEmpty()) {
                continue;
            }
            String[] identity = identityCache.computeIfAbsent(user.getUserId(), this::resolveIdentity);
            for (AttendanceSession session : sessions) {
                Member member = null;
                for (Member candidate : mine) {
                    if (candidate.getTeamId().equals(session.getTeamId())) {
                        member = candidate;
                        break;
                    }
                }
                if (member == null) {
                    continue;
                }
                // 场次开始时还没入社的人不算这一场（与汇总口径一致）
                if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                AttendanceRecord record = bySession.getOrDefault(session.getId(), Map.of())
                        .get(user.getUserId());
                int status;
                String statusText;
                if (record != null) {
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        status = 4;
                        statusText = "请假";
                    } else if (recordStatus != null && recordStatus == 2) {
                        status = 2;
                        statusText = "迟到";
                    } else {
                        status = 1;
                        statusText = "出勤";
                    }
                } else if (hasOverlappingLeave(leaves, user.getUserId(), session)) {
                    status = 4;
                    statusText = "请假";
                } else {
                    status = 3;
                    statusText = "缺勤";
                }

                shouldAttend++;
                if (status == 1) {
                    attended++;
                } else if (status == 2) {
                    attended++;
                    late++;
                } else if (status == 3) {
                    absent++;
                } else {
                    leave++;
                }

                Map<String, Object> row = new LinkedHashMap<>();
                row.put("userId", user.getUserId());
                row.put("nickName", resolveNickName(user.getUserId(), nameCache));
                row.put("className", identity[0]);
                row.put("phone", identity[1]);
                row.put("teamId", session.getTeamId());
                row.put("teamName", teamNameCache.computeIfAbsent(session.getTeamId(), this::teamName));
                row.put("sessionId", session.getId());
                row.put("sessionTitle", session.getTitle());
                row.put("startTime", fmtDateTime(session.getStartTime()));
                row.put("endTime", fmtDateTime(session.getEndTime()));
                row.put("role", member.getRole());
                row.put("status", status);
                row.put("statusText", statusText);
                row.put("checkinTime", record == null ? null : fmtDateTime(record.getCheckinTime()));
                row.put("method", record == null ? null : record.getMethod());
                row.put("methodText", methodText(record == null ? null : record.getMethod()));
                records.add(row);
            }
        }
        // 按时间倒序，最近的记录在最前
        records.sort((a, b) -> String.valueOf(b.get("startTime")).compareTo(String.valueOf(a.get("startTime"))));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("shouldAttend", shouldAttend);
        summary.put("attended", attended);
        summary.put("late", late);
        summary.put("absent", absent);
        summary.put("leave", leave);
        summary.put("rate", shouldAttend == 0 ? 0 : Math.round(attended * 1000.0 / shouldAttend) / 10.0);
        result.put("summary", summary);
        return result;
    }

    /**
     * 连续缺勤预警（v1.11）：找出「最近连续 N 场都没来」的成员
     *
     * <p>落地场景：社团最怕的不是偶尔不来，而是人悄悄消失。学期末才发现就晚了。
     * 这里按场次时间倒序数连续缺勤，超过阈值就进预警名单，管理员直接打电话找人。
     *
     * @param teamId     社团ID（必填）
     * @param from       统计起点
     * @param to         统计终点
     * @param minStreak  连续缺勤阈值（默认 3）
     * @return [{userId, nickName, className, phone, role, streak, lastAttend, totalSessions}]
     */
    public List<Map<String, Object>> absenceWarning(Long teamId, Date from, Date to, int minStreak) {
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to)
                .orderByDesc(AttendanceSession::getStartTime);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);
        List<Map<String, Object>> result = new ArrayList<>();
        if (sessions.isEmpty()) {
            return result;
        }

        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);
        if (members.isEmpty()) {
            return result;
        }

        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
        recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
        Map<Long, Map<Long, AttendanceRecord>> bySession = new HashMap<>();
        for (AttendanceRecord record : recordMapper.selectList(recordQuery)) {
            bySession.computeIfAbsent(record.getSessionId(), k -> new HashMap<>())
                    .put(record.getUserId(), record);
        }

        // v2.1.2 S-05：已批准请假与报表口径一致，不计缺勤且中断连续缺勤计数
        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        Map<Long, String> nameCache = new HashMap<>();
        Map<Long, String[]> identityCache = new HashMap<>();
        int threshold = minStreak <= 0 ? 3 : minStreak;
        for (Member member : members) {
            int streak = 0;
            String lastAttend = null;
            int total = 0;
            for (AttendanceSession session : sessions) {
                if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                total++;
                AttendanceRecord record = bySession.getOrDefault(session.getId(), Map.of())
                        .get(member.getUserId());
                boolean attended = record != null && record.getStatus() != null && record.getStatus() != 3;
                if (attended) {
                    if (lastAttend == null) {
                        lastAttend = fmtDateTime(record.getCheckinTime() == null
                                ? session.getStartTime() : record.getCheckinTime());
                    }
                    // 已经找到最近一次出勤，后面的更早记录不用再数
                    continue;
                }
                // 手动标记请假或请假单与场次重叠：不累加连续缺勤，直接中止
                if (record != null && record.getStatus() != null && record.getStatus() == 3) {
                    break;
                }
                if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    break;
                }
                if (lastAttend == null) {
                    streak++;
                }
            }
            if (streak >= threshold) {
                String[] identity = identityCache.computeIfAbsent(member.getUserId(), this::resolveIdentity);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("userId", member.getUserId());
                row.put("nickName", resolveNickName(member.getUserId(), nameCache));
                row.put("className", identity[0]);
                row.put("phone", identity[1]);
                row.put("role", member.getRole());
                row.put("streak", streak);
                row.put("lastAttend", lastAttend);
                row.put("totalSessions", total);
                result.add(row);
            }
        }
        result.sort((a, b) -> Integer.compare((int) b.get("streak"), (int) a.get("streak")));
        return result;
    }

    private Map<String, Object> generateTeam(Long teamId, Date from, Date to, String periodType) {
        // 周期内没有任何场次时不生成空报表（手动指定社团时尤为常见）
        QueryWrapper<AttendanceSession> existQuery = new QueryWrapper<>();
        existQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to);
        if (sessionMapper.selectCount(existQuery) == 0) {
            return null;
        }

        // 先删旧快照（同社团同周期）
        QueryWrapper<AttendanceReport> old = new QueryWrapper<>();
        old.lambda()
                .eq(AttendanceReport::getTeamId, teamId)
                .eq(AttendanceReport::getPeriodStart, from)
                .eq(AttendanceReport::getPeriodEnd, to);
        List<AttendanceReport> oldReports = reportMapper.selectList(old);
        for (AttendanceReport oldReport : oldReports) {
            QueryWrapper<AttendanceReportItem> itemDelete = new QueryWrapper<>();
            itemDelete.lambda().eq(AttendanceReportItem::getReportId, oldReport.getId());
            reportItemMapper.delete(itemDelete);
            reportMapper.deleteById(oldReport.getId());
        }

        // 周期内场次
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to)
                .orderByAsc(AttendanceSession::getStartTime);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);

        // 在册成员（join_time 不晚于场次开始才算应到）
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);

        // 周期内通过的请假（时间与场次重叠判断在循环里做）
        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        // 周期内签到记录
        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, List<AttendanceRecord>> recordsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
            recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
            recordsBySession = recordMapper.selectList(recordQuery).stream()
                    .collect(Collectors.groupingBy(AttendanceRecord::getSessionId));
        }

        // 每个成员累计
        Map<Long, int[]> stats = new LinkedHashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (Member member : members) {
            stats.put(member.getUserId(), new int[5]); // should, attended, absent, late, leave
        }

        for (AttendanceSession session : sessions) {
            Map<Long, AttendanceRecord> byUser = recordsBySession.getOrDefault(session.getId(), List.of())
                    .stream().collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));
            for (Member member : members) {
                // 加入期间：join_time 不晚于场次开始
                if (member.getJoinTime() != null
                        && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                int[] counter = stats.get(member.getUserId());
                counter[0]++;
                AttendanceRecord record = byUser.get(member.getUserId());
                if (record != null) {
                    // v1.8：手动标的状态 3 是「请假」，不能计入出勤
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        counter[4]++;
                        continue;
                    }
                    counter[1]++;
                    if (recordStatus != null && recordStatus == 2) {
                        counter[3]++;
                    }
                } else if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    counter[4]++;
                } else {
                    counter[2]++;
                }
            }
        }

        // 写快照
        AttendanceReport report = new AttendanceReport();
        report.setTeamId(teamId);
        report.setPeriodStart(from);
        report.setPeriodEnd(to);
        report.setPeriodType(periodType);
        report.setCreateTime(new Date());

        int totalShould = 0;
        int totalAttended = 0;
        for (int[] counter : stats.values()) {
            totalShould += counter[0];
            totalAttended += counter[1];
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("sessions", sessions.size());
        summary.put("members", stats.size());
        summary.put("shouldAttend", totalShould);
        summary.put("attended", totalAttended);
        report.setSummaryJson(summary.toString());
        reportMapper.insert(report);

        for (Map.Entry<Long, int[]> entry : stats.entrySet()) {
            int[] counter = entry.getValue();
            AttendanceReportItem item = new AttendanceReportItem();
            item.setReportId(report.getId());
            item.setUserId(entry.getKey());
            item.setNickName(resolveNickName(entry.getKey(), names));
            String[] identity = resolveIdentity(entry.getKey());
            item.setClassName(identity[0]);
            item.setPhone(identity[1]);
            item.setShouldAttend(counter[0]);
            item.setAttended(counter[1]);
            item.setAbsent(counter[2]);
            item.setLate(counter[3]);
            item.setLeave(counter[4]);
            item.setRate(counter[0] == 0 ? 0.0
                    : BigDecimal.valueOf(counter[1] * 100.0 / counter[0])
                    .setScale(1, RoundingMode.HALF_UP).doubleValue());
            reportItemMapper.insert(item);
        }

        Map<String, Object> teamResult = new LinkedHashMap<>();
        teamResult.put("reportId", report.getId());
        teamResult.put("teamId", teamId);
        teamResult.put("sessions", sessions.size());
        teamResult.put("members", stats.size());
        return teamResult;
    }

    /**
     * 通过的请假是否与场次时间重叠：leave.start < session.end 且 leave.end > session.start
     */
    private boolean hasOverlappingLeave(List<LeaveRequest> leaves, Long userId, AttendanceSession session) {
        for (LeaveRequest leave : leaves) {
            if (!Objects.equals(leave.getUserId(), userId)) {
                continue;
            }
            if (leave.getStartTime().before(session.getEndTime())
                    && leave.getEndTime().after(session.getStartTime())) {
                return true;
            }
        }
        return false;
    }

    private String resolveNickName(Long userId, Map<Long, String> cache) {
        return cache.computeIfAbsent(userId, id -> {
            User user = userService.getById(id);
            return user == null ? null : user.getNickname();
        });
    }

    /**
     * 反查成员身份：[className, phone]。
     *
     * <p>学生账号 username 形如 {@code stu_{rosterId}}，据此反查 student_roster 取班级与手机号；
     * 手机号解析不到时回落 sys_user.phone；班级解析不到返回 null。
     *
     * <p>v1.11：教师账号（user_kind=1）在报表/考勤名单里原本班级列为空，显示成「-」，
     * 看起来像数据缺失。现在直接返回「指导教师」，与花名册学生区分开。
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
                StudentRoster roster = studentRosterMapper.selectById(rosterId);
                if (roster != null) {
                    if (roster.getClassName() != null) {
                        className = roster.getClassName();
                    }
                    if (roster.getPhone() != null) {
                        phone = roster.getPhone();
                    }
                }
            } catch (NumberFormatException ignore) {
                // 非标准 stu_ 前缀或非法 ID，忽略，回落 user.phone
            }
        } else if (user.getUserKind() != null && user.getUserKind() == 1) {
            // v1.11：指导教师不忽略班级列，直接写「指导教师」
            className = "指导教师";
        }
        return new String[]{className, phone};
    }
}
