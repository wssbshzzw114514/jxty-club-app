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
 * <p>查询权限：管理员看全社团；教师/社长仅自己管理的社团（member role∈{1,2,3}）。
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

    public ReportController(ReportService reportService,
                            AttendanceReportMapper reportMapper,
                            AttendanceReportItemMapper reportItemMapper,
                            PermissionService permissionService,
                            MemberMapper memberMapper) {
        this.reportService = reportService;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.permissionService = permissionService;
        this.memberMapper = memberMapper;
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
            periodType = "custom";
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
        return ResultUtils.success("生成完成", reportService.generate(fromDate, toDate, periodType));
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
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", admin ? reports.getTotal() : visible.size());
        data.put("currentPage", reports.getCurrent());
        data.put("size", reports.getSize());
        data.put("records", visible);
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
        if (!admin && !permissionService.isClubManager(userId, report.getTeamId())) {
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
