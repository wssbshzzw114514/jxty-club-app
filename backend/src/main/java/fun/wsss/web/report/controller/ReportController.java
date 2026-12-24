package fun.wsss.web.report.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.club.entity.ClubTeamVo;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.permission.service.PermissionService;
import fun.wsss.web.report.entity.AttendanceReport;
import fun.wsss.web.report.entity.AttendanceReportItem;
import fun.wsss.web.report.mapper.AttendanceReportItemMapper;
import fun.wsss.web.report.mapper.AttendanceReportMapper;
import fun.wsss.web.report.service.ReportExportService;
import fun.wsss.web.report.service.ReportService;
import fun.wsss.web.report.task.ReportScheduleConfig;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 考勤报表控制器
 *
 * <p>查询权限：管理员看全社团；教师/社长仅自己管理的社团（member role∈{2,3}）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/report")
public class ReportController {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("GMT+8");

    private final ReportService reportService;
    private final ReportExportService reportExportService;
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final PermissionService permissionService;
    private final MemberMapper memberMapper;
    private final fun.wsss.web.team.service.TeamService teamService;

    public ReportController(ReportService reportService,
                            ReportExportService reportExportService,
                            AttendanceReportMapper reportMapper,
                            AttendanceReportItemMapper reportItemMapper,
                            PermissionService permissionService,
                            MemberMapper memberMapper,
                            fun.wsss.web.team.service.TeamService teamService) {
        this.reportService = reportService;
        this.reportExportService = reportExportService;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.permissionService = permissionService;
        this.memberMapper = memberMapper;
        this.teamService = teamService;
    }

    private boolean isAdmin(Integer isAdmin) {
        return isAdmin != null && isAdmin == 1;
    }

    private Set<Long> managedTeamIds(Long userId) {
        return memberMapper.selectManagedTeams(userId).stream()
                .map(ClubTeamVo::getTeamId)
                .collect(Collectors.toSet());
    }

    /**
     * 手动触发生成（管理员/社长；可带 {from,to}，缺省按系统配置的上一周期）
     *
     * @param body   {from?, to?}（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss）
     * @param userId 当前用户
     * @param isAdmin 是否管理员（来自 token）
     * @return 生成结果
     */
    @PostMapping("/generate")
    public ResultVo generate(@RequestBody(required = false) Map<String, String> body,
                             @RequestAttribute(value = "userId", required = false) Long userId,
                             @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin(isAdmin);
        if (!admin && managedTeamIds(userId).isEmpty()) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }

        String from = body == null ? null : body.get("from");
        String to = body == null ? null : body.get("to");
        String periodType;
        Date fromDate;
        Date toDate;
        if (StringUtils.isNotEmpty(from) && StringUtils.isNotEmpty(to)) {
            periodType = StringUtils.isNotEmpty(body.get("periodType"))
                    ? body.get("periodType") : "custom";
            fromDate = parseDate(from, false);
            toDate = parseDate(to, true);
        } else {
            periodType = "daily";
            Map<String, Date> period = ReportScheduleConfig.lastPeriod(periodType);
            fromDate = period.get("from");
            toDate = period.get("to");
        }
        if (fromDate == null || toDate == null || !toDate.after(fromDate)) {
            return ResultUtils.error("时间范围不正确");
        }
        Long teamId = null;
        String rawTeamId = body == null ? null : body.get("teamId");
        if (StringUtils.isNotEmpty(rawTeamId)) {
            try {
                teamId = Long.valueOf(rawTeamId.trim());
            } catch (NumberFormatException e) {
                return ResultUtils.error("社团ID不正确");
            }
        }
        if (teamId != null && !admin && !managedTeamIds(userId).contains(teamId)) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        Map<String, Object> result = reportService.generate(fromDate, toDate, periodType, teamId);
        return ResultUtils.success("生成完成", result);
    }

    /**
     * 手动调取数据（预览，不落库）
     *
     * <p>后台在生成报表前先按时间段核对每个社团的场次与出勤数据。
     *
     * @param from    开始日期（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss）
     * @param to      结束日期
     * @param teamId  社团筛选（可选）
     * @param userId  当前用户
     * @param isAdmin 是否管理员
     * @return 每个社团一行的统计
     */
    @GetMapping("/preview")
    public ResultVo preview(@RequestParam(required = false) String from,
                            @RequestParam(required = false) String to,
                            @RequestParam(required = false) Long teamId,
                            @RequestParam(required = false, defaultValue = "false") Boolean detail,
                            @RequestAttribute(value = "userId", required = false) Long userId,
                            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin(isAdmin);
        if (!admin && managedTeamIds(userId).isEmpty()) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        if (teamId != null && !admin && !managedTeamIds(userId).contains(teamId)) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        Date fromDate;
        Date toDate;
        if (StringUtils.isEmpty(from) || StringUtils.isEmpty(to)) {
            Map<String, Date> period = ReportScheduleConfig.lastPeriod("daily");
            fromDate = period.get("from");
            toDate = period.get("to");
        } else {
            fromDate = parseDate(from, false);
            toDate = parseDate(to, true);
        }
        if (fromDate == null || toDate == null || !toDate.after(fromDate)) {
            return ResultUtils.error("时间范围不正确");
        }
        // v2.1.2 S-04：非管理员收窄到本人管理的社团，detail=true 也不会泄露全校逐人明细
        Set<Long> managed = admin ? null : managedTeamIds(userId);
        List<Map<String, Object>> rows = reportService.preview(fromDate, toDate, teamId, managed);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("from", fromDate);
        data.put("to", toDate);
        data.put("teams", rows);
        // v1.8：detail=true 时附上逐人明细（精确到人名）
        if (Boolean.TRUE.equals(detail)) {
            List<Map<String, Object>> members = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                Object tid = row.get("teamId");
                if (!(tid instanceof Number number)) {
                    continue;
                }
                for (Map<String, Object> member : reportService.memberDetails(number.longValue(), fromDate, toDate)) {
                    Map<String, Object> item = new LinkedHashMap<>(member);
                    item.put("teamId", number.longValue());
                    item.put("teamName", row.get("teamName"));
                    members.add(item);
                }
            }
            data.put("members", members);
        }
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 逐人考勤明细（v1.8）：精确到人名查看某社团在时间段内的考勤情况
     *
     * @param teamId 社团ID（不传则返回全部有场次的社团）
     * @param from   开始日期
     * @param to     结束日期
     * @return [{teamId, teamName, userId, nickName, className, phone, shouldAttend, attended, absent, late, leave, rate}]
     */
    @GetMapping("/member-details")
    public ResultVo memberDetails(@RequestParam(required = false) Long teamId,
                                  @RequestParam(required = false) String from,
                                  @RequestParam(required = false) String to,
                                  @RequestAttribute(value = "userId", required = false) Long userId,
                                  @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin(isAdmin);
        Set<Long> managed = admin ? null : managedTeamIds(userId);
        if (!admin && managed.isEmpty()) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        if (!admin && teamId == null) {
            // v1.14 P1-04：不传 teamId 时原实现会返回全校成员的逐人明细。
            // 非管理员强制收窄到本人管理的社团，避免越权查看姓名/班级/手机号。
            return ResultUtils.error("请指定要查询的社团", StatusCode.BAD_REQUEST);
        }
        if (teamId != null && !admin && !managed.contains(teamId)) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        Date fromDate;
        Date toDate;
        if (StringUtils.isEmpty(from) || StringUtils.isEmpty(to)) {
            Map<String, Date> period = ReportScheduleConfig.lastPeriod("daily");
            fromDate = period.get("from");
            toDate = period.get("to");
        } else {
            fromDate = parseDate(from, false);
            toDate = parseDate(to, true);
        }
        if (fromDate == null || toDate == null || !toDate.after(fromDate)) {
            return ResultUtils.error("时间范围不正确");
        }
        List<Map<String, Object>> teams = reportService.preview(fromDate, toDate, teamId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : teams) {
            Object tid = row.get("teamId");
            if (!(tid instanceof Number number)) {
                continue;
            }
            for (Map<String, Object> member : reportService.memberDetails(number.longValue(), fromDate, toDate)) {
                Map<String, Object> item = new LinkedHashMap<>(member);
                item.put("teamId", number.longValue());
                item.put("teamName", row.get("teamName"));
                result.add(item);
            }
        }
        return ResultUtils.success("查询成功", result);
    }

    /**
     * 场次逐人明细（v1.11）：某年某月某天某时某场考勤、某个人的出勤情况
     *
     * <p>报表详情弹窗用它展开「场次明细」页签；导出的第三张 sheet 也是同一份数据。
     *
     * @param teamId 社团ID（必填）
     * @param from   开始时间
     * @param to     结束时间
     * @param userId 当前用户
     * @param isAdmin 是否管理员
     * @return [{sessionId, sessionTitle, startTime, className, nickName, phone, role, status, statusText, checkinTime, methodText}]
     */
    @GetMapping("/session-details")
    public ResultVo sessionDetails(@RequestParam Long teamId,
                                   @RequestParam(required = false) String from,
                                   @RequestParam(required = false) String to,
                                   @RequestAttribute(value = "userId", required = false) Long userId,
                                   @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin(isAdmin);
        if (!admin && !permissionService.isAttendanceManager(userId, teamId)) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        Date fromDate = parseDate(from, false);
        Date toDate = parseDate(to, true);
        if (fromDate == null || toDate == null) {
            return ResultUtils.error("时间范围不正确");
        }
        return ResultUtils.success("查询成功", reportService.sessionDetails(teamId, fromDate, toDate));
    }

    /**
     * 场次逐人明细导出（v1.12，CSV）：与页面看到的明细同一份数据，Excel 打开即用
     *
     * <p>网页上「场次逐人明细」一直有，但导出没有覆盖到它——管理员交差时只能截图。
     * 现在把明细铺平导出（含缺勤推导：没签到也没请假的人单独成行，不会被漏掉）。
     *
     * @param teamId 社团ID（必填）
     * @param from   开始时间
     * @param to     结束时间
     * @param userId 当前用户
     * @param isAdmin 是否管理员
     * @return CSV 文件
     */
    @GetMapping("/session-details/export")
    public org.springframework.http.ResponseEntity<byte[]> exportSessionDetails(
            @RequestParam Long teamId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestAttribute(value = "userId", required = false) Long userId,
            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return org.springframework.http.ResponseEntity.status(401).build();
        }
        boolean admin = isAdmin(isAdmin);
        if (!admin && !permissionService.isAttendanceManager(userId, teamId)) {
            return org.springframework.http.ResponseEntity.status(403).build();
        }
        Date fromDate = parseDate(from, false);
        Date toDate = parseDate(to, true);
        if (fromDate == null || toDate == null) {
            return org.springframework.http.ResponseEntity.badRequest().build();
        }
        List<Map<String, Object>> rows = reportService.sessionDetails(teamId, fromDate, toDate);

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("场次时间,场次名称,班级,姓名,手机号,角色,出勤状态,签到时间,签到方式\r\n");
        for (Map<String, Object> row : rows) {
            csv.append(csvCell(str(row.get("startTime")))).append(',')
                    .append(csvCell(str(row.get("sessionTitle")))).append(',')
                    .append(csvCell(str(row.get("className")))).append(',')
                    .append(csvCell(str(row.get("nickName")))).append(',')
                    .append(csvCell(str(row.get("phone")))).append(',')
                    .append(csvCell(roleTextOf(row.get("role")))).append(',')
                    .append(csvCell(str(row.get("statusText")))).append(',')
                    .append(csvCell(str(row.get("checkinTime")))).append(',')
                    .append(csvCell(str(row.get("methodText"))))
                    .append("\r\n");
        }
        String fileName = "签到明细-" + ymd(fromDate) + "_" + ymd(toDate) + "-" + safeName(teamNameOf(teamId)) + ".csv";
        String encoded = java.net.URLEncoder.encode(fileName, java.nio.charset.StandardCharsets.UTF_8)
                .replace("+", "%20");
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded)
                .contentType(new org.springframework.http.MediaType("text", "csv",
                        java.nio.charset.StandardCharsets.UTF_8))
                .body(csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * v1.13：直接导出「每个社团每次出勤」的 xlsx，跳过手动生成报表/选择快照。
     *
     * <p>管理员可空 teamId 导全部社团；社长/教师只能导自己管理的社团。
     * 文件名与工作簿标题都带社团名称 + 某年某月某日某时某分的出勤。
     *
     * @param teamId 社团ID（管理员可空=全部社团）
     * @param from   开始日期
     * @param to     结束日期
     * @param userId 当前用户
     * @param isAdmin 是否管理员
     * @return xlsx 文件
     */
    @GetMapping("/attendance-export")
    public org.springframework.http.ResponseEntity<byte[]> attendanceExport(
            @RequestParam(required = false) Long teamId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestAttribute(value = "userId", required = false) Long userId,
            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return org.springframework.http.ResponseEntity.status(401).build();
        }
        boolean admin = isAdmin(isAdmin);
        if (teamId != null && !admin && !permissionService.isAttendanceManager(userId, teamId)) {
            return org.springframework.http.ResponseEntity.status(403).build();
        }
        if (teamId == null && !admin) {
            return org.springframework.http.ResponseEntity.status(403).build();
        }
        Date fromDate = parseDate(from, false);
        Date toDate = parseDate(to, true);
        if (fromDate == null || toDate == null) {
            return org.springframework.http.ResponseEntity.badRequest().build();
        }

        List<fun.wsss.web.team.entity.Team> teams;
        if (teamId != null) {
            fun.wsss.web.team.entity.Team team = teamService.getById(teamId);
            teams = team == null ? List.of() : List.of(team);
        } else {
            teams = teamService.list();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (fun.wsss.web.team.entity.Team team : teams) {
            rows.addAll(reportService.sessionDetails(team.getId(), fromDate, toDate));
        }

        byte[] bytes;
        try {
            bytes = reportExportService.exportSessionAttendance(rows);
        } catch (java.io.IOException e) {
            return org.springframework.http.ResponseEntity.status(500).build();
        }

        String label = teamId != null ? safeName(teamNameOf(teamId)) : "全部社团";
        String firstStart = rows.isEmpty() ? "" : str(rows.get(0).get("startTime"));
        boolean oneSession = !rows.isEmpty() && rows.stream()
                .allMatch(r -> java.util.Objects.equals(r.get("sessionId"), rows.get(0).get("sessionId")));
        String fileName = oneSession && firstStart.length() >= 16
                ? "出勤明细-" + label + "-" + chineseTime(firstStart) + ".xlsx"
                : "出勤明细-" + label + "-" + ymd(fromDate) + "_" + ymd(toDate) + ".xlsx";
        String encoded = java.net.URLEncoder.encode(fileName, java.nio.charset.StandardCharsets.UTF_8)
                .replace("+", "%20");
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded)
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    /** 2026-12-09 16:05:00 → 2026年12月09日16时05分 */
    private String chineseTime(String value) {
        String[] day = value.substring(0, 10).split("-");
        return day[0] + "年" + day[1] + "月" + day[2] + "日"
                + value.substring(11, 13) + "时" + value.substring(14, 16) + "分";
    }

    private String roleTextOf(Object role) {
        int code = role == null ? 0 : Integer.parseInt(String.valueOf(role));
        if (code == 2) {
            return "社长";
        }
        if (code == 3) {
            return "指导教师";
        }
        return "普通成员";
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * 个人考勤档案（v1.11）：按姓名 / 手机号 / 班级查某人的全部签到记录
     *
     * <p>学生申诉「我明明来了」时，不用一场一场点开找，输个名字就能拿到
     * 「哪一场、几点签的、怎么签的」。
     *
     * @param keyword 姓名 / 手机号 / 班级
     * @param from    开始时间
     * @param to      结束时间
     * @param userId  当前用户
     * @param isAdmin 是否管理员
     * @return {persons:[...], records:[...]}
     */
    @GetMapping("/person-profile")
    public ResultVo personProfile(@RequestParam String keyword,
                                  @RequestParam(required = false) String from,
                                  @RequestParam(required = false) String to,
                                  @RequestAttribute(value = "userId", required = false) Long userId,
                                  @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin(isAdmin);
        Set<Long> managed = admin ? null : managedTeamIds(userId);
        if (!admin && managed.isEmpty()) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        if (StringUtils.isEmpty(keyword) || keyword.trim().length() < 1) {
            return ResultUtils.error("请输入姓名、手机号或班级", StatusCode.BAD_REQUEST);
        }
        Date fromDate;
        Date toDate;
        if (StringUtils.isEmpty(from) || StringUtils.isEmpty(to)) {
            Map<String, Date> period = ReportScheduleConfig.lastPeriod("monthly");
            fromDate = period.get("from");
            toDate = period.get("to");
        } else {
            fromDate = parseDate(from, false);
            toDate = parseDate(to, true);
        }
        if (fromDate == null || toDate == null) {
            return ResultUtils.error("时间范围不正确");
        }
        return ResultUtils.success("查询成功",
                reportService.personProfile(keyword, fromDate, toDate, 500, managed));
    }

    /**
     * 连续缺勤预警（v1.11）：最近连续 N 场没来的成员
     *
     * @param teamId    社团ID
     * @param from      开始时间
     * @param to        结束时间
     * @param minStreak 连续缺勤阈值（默认 3）
     * @param userId    当前用户
     * @param isAdmin   是否管理员
     * @return 预警名单
     */
    @GetMapping("/absence-warning")
    public ResultVo absenceWarning(@RequestParam Long teamId,
                                   @RequestParam(required = false) String from,
                                   @RequestParam(required = false) String to,
                                   @RequestParam(required = false, defaultValue = "3") Integer minStreak,
                                   @RequestAttribute(value = "userId", required = false) Long userId,
                                   @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin(isAdmin);
        if (!admin && !permissionService.isAttendanceManager(userId, teamId)) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        Date fromDate;
        Date toDate;
        if (StringUtils.isEmpty(from) || StringUtils.isEmpty(to)) {
            Map<String, Date> period = ReportScheduleConfig.lastPeriod("monthly");
            fromDate = period.get("from");
            toDate = period.get("to");
        } else {
            fromDate = parseDate(from, false);
            toDate = parseDate(to, true);
        }
        if (fromDate == null || toDate == null) {
            return ResultUtils.error("时间范围不正确");
        }
        return ResultUtils.success("查询成功",
                reportService.absenceWarning(teamId, fromDate, toDate, minStreak == null ? 3 : minStreak));
    }

    /**
     * 删除报表快照（仅平台管理员）
     *
     * @param id      快照ID
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @DeleteMapping("/{id}")
    public ResultVo delete(@PathVariable("id") Long id,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (!isAdmin(isAdmin)) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        AttendanceReport report = reportMapper.selectById(id);
        if (report == null) {
            return ResultUtils.error("报表不存在");
        }
        QueryWrapper<AttendanceReportItem> itemDelete = new QueryWrapper<>();
        itemDelete.lambda().eq(AttendanceReportItem::getReportId, id);
        reportItemMapper.delete(itemDelete);
        return reportMapper.deleteById(id) > 0
                ? ResultUtils.success("已删除")
                : ResultUtils.error("删除失败");
    }

    /**
     * 报表快照查询
     *
     * @param teamId      社团筛选（可选）
     * @param periodType  周期类型筛选（可选）
     * @param from        周期开始筛选（可选）
     * @param to          周期结束筛选（可选）
     * @param currentPage 页码
     * @param pageSize    每页条数
     * @param userId      当前用户
     * @param isAdmin     是否管理员（来自 token）
     * @return 分页快照
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(required = false) Long teamId,
                         @RequestParam(required = false) String periodType,
                         @RequestParam(required = false) String from,
                         @RequestParam(required = false) String to,
                         @RequestParam(defaultValue = "1") Integer currentPage,
                         @RequestParam(defaultValue = "10") Integer pageSize,
                         @RequestAttribute(value = "userId", required = false) Long userId,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        boolean admin = isAdmin(isAdmin);
        Set<Long> managed = admin ? null : managedTeamIds(userId);
        if (!admin && managed.isEmpty()) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        if (teamId != null && !admin && !managed.contains(teamId)) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }

        Page<AttendanceReport> page = new Page<>(currentPage, pageSize);
        QueryWrapper<AttendanceReport> query = new QueryWrapper<>();
        query.lambda()
                .eq(teamId != null, AttendanceReport::getTeamId, teamId)
                .in(!admin, AttendanceReport::getTeamId, managed)
                .eq(StringUtils.isNotEmpty(periodType), AttendanceReport::getPeriodType, periodType)
                .ge(StringUtils.isNotEmpty(from), AttendanceReport::getPeriodStart, parseDate(from, false))
                .le(StringUtils.isNotEmpty(to), AttendanceReport::getPeriodEnd, parseDate(to, true))
                .orderByDesc(AttendanceReport::getId);
        IPage<AttendanceReport> reports = reportMapper.selectPage(page, query);

        // v2.1.2 S-04：权限在 SQL 层收窄，分页 total 与记录一致
        List<AttendanceReport> visible = reports.getRecords();
        // v1.8：报表列表补上社团名称，不用只看 ID
        Map<Long, String> teamNames = new HashMap<>();
        List<Map<String, Object>> records = new ArrayList<>();
        for (AttendanceReport report : visible) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", report.getId());
            row.put("teamId", report.getTeamId());
            row.put("teamName", teamNames.computeIfAbsent(report.getTeamId(), tid -> {
                fun.wsss.web.team.entity.Team team = teamService.getById(tid);
                return team == null ? ("社团 " + tid) : team.getName();
            }));
            row.put("periodStart", report.getPeriodStart());
            row.put("periodEnd", report.getPeriodEnd());
            row.put("periodType", report.getPeriodType());
            row.put("summaryJson", report.getSummaryJson());
            row.put("createTime", report.getCreateTime());
            records.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", reports.getTotal());
        data.put("currentPage", reports.getCurrent());
        data.put("size", reports.getSize());
        data.put("records", records);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 快照明细（每成员一行）
     *
     * @param id     快照ID
     * @param userId 当前用户
     * @param isAdmin 是否管理员（来自 token）
     * @return 明细
     */
    @GetMapping("/detail/{id}")
    public ResultVo detail(@PathVariable("id") Long id,
                           @RequestAttribute(value = "userId", required = false) Long userId,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        AttendanceReport report = reportMapper.selectById(id);
        if (report == null) {
            return ResultUtils.error("报表不存在");
        }
        boolean admin = isAdmin(isAdmin);
        if (!admin && !permissionService.isAttendanceManager(userId, report.getTeamId())) {
            return ResultUtils.error("没有该社团的管理权限", StatusCode.FORBIDDEN);
        }
        QueryWrapper<AttendanceReportItem> query = new QueryWrapper<>();
        query.lambda().eq(AttendanceReportItem::getReportId, id).orderByAsc(AttendanceReportItem::getId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("report", report);
        data.put("items", reportItemMapper.selectList(query));
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 导出考勤报表（v1.11 升级：xlsx 三层 sheet）
     *
     * <p>导出内容分三张表：
     * <ol>
     *   <li>社团汇总：整体出勤率</li>
     *   <li>成员汇总：每个人应到/实到/缺勤</li>
     *   <li>场次明细：某年某月某天某时某场考勤、某个人的出勤情况（几点签、怎么签）</li>
     * </ol>
     * 传 {@code format=csv} 仍可拿到旧的单表 CSV，方便老用户延续习惯。
     *
     * @param id      快照ID
     * @param format  xlsx（默认）/ csv
     * @param isAdmin 是否管理员（来自 token）
     * @return 文件
     */
    @GetMapping("/{id}/export")
    public org.springframework.http.ResponseEntity<byte[]> export(
            @PathVariable("id") Long id,
            @RequestParam(required = false, defaultValue = "xlsx") String format,
            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (!isAdmin(isAdmin)) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body("没有权限执行该操作".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        AttendanceReport report = reportMapper.selectById(id);
        if (report == null) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                    .body("报表不存在".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        if ("csv".equalsIgnoreCase(format)) {
            return exportCsv(report);
        }
        try {
            byte[] bytes = reportExportService.exportOne(id);
            if (bytes == null) {
                return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                        .body("报表不存在".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            return fileResponse(bytes, reportFileName(List.of(report)));
        } catch (java.io.IOException e) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("导出失败，请稍后重试".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    /**
     * 批量导出考勤报表（v1.11）
     *
     * <p>把选中的多份报表合并进同一个 xlsx（社团汇总 / 成员汇总 / 场次明细 三张表），
     * 避免「导出 20 个文件再自己拼」。
     *
     * @param body    {ids:[1,2,3]}
     * @param isAdmin 是否管理员
     * @return xlsx 文件
     */
    @PostMapping("/batch-export")
    public org.springframework.http.ResponseEntity<byte[]> batchExport(
            @RequestBody(required = false) Map<String, Object> body,
            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (!isAdmin(isAdmin)) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body("没有权限执行该操作".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        List<Long> ids = parseIdList(body == null ? null : body.get("ids"));
        if (ids.isEmpty()) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.BAD_REQUEST)
                    .body("请先选择要导出的报表".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        List<AttendanceReport> reports = new ArrayList<>();
        for (Long id : ids) {
            AttendanceReport report = reportMapper.selectById(id);
            if (report != null) {
                reports.add(report);
            }
        }
        if (reports.isEmpty()) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                    .body("选中的报表都不存在".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        try {
            byte[] bytes = reportExportService.exportBatch(ids);
            if (bytes == null) {
                return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                        .body("选中的报表都不存在".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            return fileResponse(bytes, reportFileName(reports));
        } catch (java.io.IOException e) {
            return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("导出失败，请稍后重试".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    /**
     * 批量删除报表快照（v1.11）
     *
     * @param body    {ids:[1,2,3]}
     * @param isAdmin 是否管理员
     * @return 删除结果
     */
    @PostMapping("/batch-delete")
    public ResultVo batchDelete(@RequestBody(required = false) Map<String, Object> body,
                                @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (!isAdmin(isAdmin)) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        List<Long> ids = parseIdList(body == null ? null : body.get("ids"));
        if (ids.isEmpty()) {
            return ResultUtils.error("请先选择要删除的报表", StatusCode.BAD_REQUEST);
        }
        int deleted = 0;
        for (Long id : ids) {
            if (reportMapper.selectById(id) == null) {
                continue;
            }
            QueryWrapper<AttendanceReportItem> itemDelete = new QueryWrapper<>();
            itemDelete.lambda().eq(AttendanceReportItem::getReportId, id);
            reportItemMapper.delete(itemDelete);
            deleted += reportMapper.deleteById(id);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("requested", ids.size());
        data.put("deleted", deleted);
        return ResultUtils.success("已删除 " + deleted + " 份报表", data);
    }

    /**
     * 旧版 CSV 导出（保留兼容）
     *
     * <p>列：班级,姓名,手机号,应到,实到,缺勤,迟到,请假,出勤率。
     */
    private org.springframework.http.ResponseEntity<byte[]> exportCsv(AttendanceReport report) {
        QueryWrapper<AttendanceReportItem> query = new QueryWrapper<>();
        query.lambda().eq(AttendanceReportItem::getReportId, report.getId())
                .orderByAsc(AttendanceReportItem::getId);
        List<AttendanceReportItem> items = reportItemMapper.selectList(query);

        StringBuilder csv = new StringBuilder();
        csv.append("\uFEFF"); // UTF-8 BOM，Excel 识别中文
        csv.append("班级,姓名,手机号,应到,实到,缺勤,迟到,请假,出勤率\r\n");
        for (AttendanceReportItem item : items) {
            csv.append(csvCell(item.getClassName())).append(',')
                    .append(csvCell(item.getNickName())).append(',')
                    .append(csvCell(item.getPhone())).append(',')
                    .append(item.getShouldAttend() == null ? 0 : item.getShouldAttend()).append(',')
                    .append(item.getAttended() == null ? 0 : item.getAttended()).append(',')
                    .append(item.getAbsent() == null ? 0 : item.getAbsent()).append(',')
                    .append(item.getLate() == null ? 0 : item.getLate()).append(',')
                    .append(item.getLeave() == null ? 0 : item.getLeave()).append(',')
                    .append(item.getRate() == null ? "0.0%" : formatRate(item.getRate()))
                    .append("\r\n");
        }
        byte[] bytes = csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=attendance-report-" + report.getId() + ".csv")
                .contentType(new org.springframework.http.MediaType("text", "csv",
                        java.nio.charset.StandardCharsets.UTF_8))
                .body(bytes);
    }

    /** 统一文件响应头（文件名走 RFC 5987，中文名也能正常落盘） */
    private org.springframework.http.ResponseEntity<byte[]> fileResponse(byte[] bytes, String fileName) {
        String encoded = java.net.URLEncoder.encode(fileName,
                java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded)
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    /**
     * 导出文件名：考勤报表-2026-11-01_2026-11-30-吉他社.xlsx（批量时带上份数）
     */
    private String reportFileName(List<AttendanceReport> reports) {
        if (reports.size() == 1) {
            AttendanceReport report = reports.get(0);
            return "考勤报表-" + ymd(report.getPeriodStart()) + "_" + ymd(report.getPeriodEnd())
                    + "-" + safeName(teamNameOf(report.getTeamId())) + ".xlsx";
        }
        Date min = null;
        Date max = null;
        for (AttendanceReport report : reports) {
            if (report.getPeriodStart() != null && (min == null || report.getPeriodStart().before(min))) {
                min = report.getPeriodStart();
            }
            if (report.getPeriodEnd() != null && (max == null || report.getPeriodEnd().after(max))) {
                max = report.getPeriodEnd();
            }
        }
        return "考勤报表-" + ymd(min) + "_" + ymd(max) + "-共" + reports.size() + "份.xlsx";
    }

    private String ymd(Date date) {
        if (date == null) {
            return "未知";
        }
        return java.time.LocalDateTime.ofInstant(date.toInstant(), ZONE)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"));
    }

    private String teamNameOf(Long teamId) {
        if (teamId == null) {
            return "未知社团";
        }
        fun.wsss.web.team.entity.Team team = teamService.getById(teamId);
        return team == null ? ("社团" + teamId) : team.getName();
    }

    private String safeName(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    /** 解析 {ids:[...]}，兼容数字与字符串 */
    private List<Long> parseIdList(Object raw) {
        List<Long> ids = new ArrayList<>();
        if (!(raw instanceof List<?> items)) {
            return ids;
        }
        for (Object item : items) {
            if (item instanceof Number number) {
                ids.add(number.longValue());
            } else if (item != null) {
                try {
                    ids.add(Long.parseLong(String.valueOf(item).trim()));
                } catch (NumberFormatException ignored) {
                    // 非法项直接跳过
                }
            }
        }
        return ids;
    }

    /**
     * CSV 单元格转义：包裹引号并转义内部引号
     */
    private String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String v = value;
        // v2.1.2 S-15：防止 Excel 把单元格当公式执行
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    /**
     * 出勤率格式化：保留 1 位小数 + %
     */
    private String formatRate(Double rate) {
        return String.format(java.util.Locale.ROOT, "%.1f%%", rate);
    }

    /**
     * 宽松解析时间：支持 yyyy-MM-dd 与 yyyy-MM-dd HH:mm:ss，
     * endOfDay=true 时日期按当天 23:59:59 处理
     */
    private Date parseDate(String text, boolean endOfDay) {
        if (StringUtils.isEmpty(text)) {
            return null;
        }
        try {
            if (text.trim().length() == 10) {
                LocalDate date = LocalDate.parse(text.trim());
                LocalDateTime dateTime = endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
                return Date.from(dateTime.atZone(ZONE).toInstant());
            }
            return Date.from(LocalDateTime.parse(text.trim(), DATE_TIME).atZone(ZONE).toInstant());
        } catch (Exception e) {
            return null;
        }
    }
}
