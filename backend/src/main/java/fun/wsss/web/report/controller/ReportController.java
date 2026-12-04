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
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final PermissionService permissionService;
    private final MemberMapper memberMapper;
    private final fun.wsss.web.team.service.TeamService teamService;

    public ReportController(ReportService reportService,
                            AttendanceReportMapper reportMapper,
                            AttendanceReportItemMapper reportItemMapper,
                            PermissionService permissionService,
                            MemberMapper memberMapper,
                            fun.wsss.web.team.service.TeamService teamService) {
        this.reportService = reportService;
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
        List<Map<String, Object>> rows = reportService.preview(fromDate, toDate, teamId);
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
                .eq(StringUtils.isNotEmpty(periodType), AttendanceReport::getPeriodType, periodType)
                .ge(StringUtils.isNotEmpty(from), AttendanceReport::getPeriodStart, parseDate(from, false))
                .le(StringUtils.isNotEmpty(to), AttendanceReport::getPeriodEnd, parseDate(to, true))
                .orderByDesc(AttendanceReport::getId);
        IPage<AttendanceReport> reports = reportMapper.selectPage(page, query);

        // 非管理员只保留自己管理的社团
        List<AttendanceReport> visible = reports.getRecords();
        if (!admin) {
            visible = visible.stream()
                    .filter(r -> managed.contains(r.getTeamId()))
                    .collect(Collectors.toList());
        }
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
        data.put("total", admin ? reports.getTotal() : visible.size());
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
     * 导出考勤报表（仅平台管理员）
     *
     * <p>CSV 格式（UTF-8 带 BOM，Excel 可直接打开），列：
     * 班级,姓名,手机号,应到,实到,缺勤,迟到,请假,出勤率。
     *
     * @param id      快照ID
     * @param isAdmin 是否管理员（来自 token）
     * @return CSV 文件
     */
    @GetMapping("/{id}/export")
    public org.springframework.http.ResponseEntity<byte[]> export(
            @PathVariable("id") Long id,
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
        QueryWrapper<AttendanceReportItem> query = new QueryWrapper<>();
        query.lambda().eq(AttendanceReportItem::getReportId, id).orderByAsc(AttendanceReportItem::getId);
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
                        "attachment; filename=attendance-report-" + id + ".csv")
                .contentType(new org.springframework.http.MediaType("text", "csv",
                        java.nio.charset.StandardCharsets.UTF_8))
                .body(bytes);
    }

    /**
     * CSV 单元格转义：包裹引号并转义内部引号
     */
    private String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String v = value;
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
