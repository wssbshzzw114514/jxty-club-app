package fun.wsss.web.report.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.report.entity.AttendanceReport;
import fun.wsss.web.report.entity.AttendanceReportItem;
import fun.wsss.web.report.mapper.AttendanceReportItemMapper;
import fun.wsss.web.report.mapper.AttendanceReportMapper;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 考勤报表导出（v1.11）
 *
 * <p><b>为什么改成 xlsx 多 sheet</b>：v1.10 及之前导出的是单张 CSV（班级/姓名/应到/实到…），
 * 只能回答「这个人一共来了几次」，回答不了「11 月 20 日 19:00 那场活动他到底来没来」。
 * 学生会真正要对账、要申诉、要给班主任看的就是场次级证据，所以导出升级成三层：
 * <ol>
 *   <li>社团汇总 —— 一次看清这个社团整体出勤率</li>
 *   <li>场次汇总 —— v1.11.1 新增，每一场分别多少人出勤/迟到/请假</li>
 *   <li>成员汇总 —— 谁缺得多，直接找人</li>
 *   <li>场次明细 —— 某年某月某天某时某场、某个人、几点签的、怎么签的</li>
 * </ol>
 * 四层放同一个工作簿，交上去就是完整证据链，不用再拼表。v1.11.1 起汇总数据
 * 按当前逐人明细实时重算，避免快照生成后补签导致「汇总和明细对不上」。
 *
 * <p>批量导出时把多份报表合并进同一工作簿（同样三张 sheet），
 * 比「导出 20 个文件再自己合并」实用得多。
 *
 * @author backend-dev（jxty-club-app v1.11）
 */
@Service
public class ReportExportService {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("GMT+8");

    private static final String SHEET_SUMMARY = "社团汇总";
    private static final String SHEET_SESSION_STATS = "场次汇总";
    private static final String SHEET_MEMBER = "成员汇总";
    private static final String SHEET_SESSION = "场次明细";

    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final ReportService reportService;
    private final TeamService teamService;
    private final fun.wsss.web.member.service.MemberService memberService;

    public ReportExportService(AttendanceReportMapper reportMapper,
                               AttendanceReportItemMapper reportItemMapper,
                               ReportService reportService,
                               TeamService teamService,
                               fun.wsss.web.member.service.MemberService memberService) {
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.reportService = reportService;
        this.teamService = teamService;
        this.memberService = memberService;
    }

    /**
     * 该社团当前成员的 userId → role 映射
     *
     * <p>报表快照明细（attendance_report_item）只存统计结果，不存角色；
     * 导出时按社团现查一次，够用且不用改表。
     */
    private Map<Long, Integer> rolesOf(Long teamId) {
        Map<Long, Integer> result = new LinkedHashMap<>();
        if (teamId == null) {
            return result;
        }
        QueryWrapper<fun.wsss.web.member.entity.Member> query = new QueryWrapper<>();
        query.lambda().eq(fun.wsss.web.member.entity.Member::getTeamId, teamId)
                .eq(fun.wsss.web.member.entity.Member::getStatus, 1);
        for (fun.wsss.web.member.entity.Member member : memberService.list(query)) {
            result.put(member.getUserId(), member.getRole());
        }
        return result;
    }

    /**
     * 导出一份报表（三层 sheet）
     *
     * @param reportId 报表快照ID
     * @return xlsx 字节；报表不存在返回 null
     */
    public byte[] exportOne(Long reportId) throws IOException {
        AttendanceReport report = reportMapper.selectById(reportId);
        if (report == null) {
            return null;
        }
        return exportReports(List.of(report));
    }

    /**
     * 批量导出多份报表（合并到一个工作簿）
     *
     * @param reportIds 报表ID列表
     * @return xlsx 字节；全部不存在返回 null
     */
    public byte[] exportBatch(List<Long> reportIds) throws IOException {
        List<AttendanceReport> reports = new ArrayList<>();
        for (Long id : reportIds) {
            AttendanceReport report = id == null ? null : reportMapper.selectById(id);
            if (report != null) {
                reports.add(report);
            }
        }
        if (reports.isEmpty()) {
            return null;
        }
        return exportReports(reports);
    }

    /**
     * v1.13：按「每场出勤」直接导出，不再生成/选择报表快照。
     *
     * <p>每个场次一个区块：标题带社团名称与「某年某月某日某时某分出勤」，
     * 紧跟该场统计（应到/实到/迟到/缺勤/请假/出勤率），再铺平每位成员的出勤状态。
     * 管理员要交差的就是这份逐场证据，不用先手动生成报表再挑记录导出。
     *
     * @param rows {@link ReportService#sessionDetails(Long, Date, Date)} 的结果（可多社团拼在一起）
     * @return xlsx 字节
     */
    public byte[] exportSessionAttendance(List<Map<String, Object>> rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            Sheet sheet = workbook.createSheet("出勤明细");

            Map<Object, List<Map<String, Object>>> bySession = new LinkedHashMap<>();
            for (Map<String, Object> row : rows) {
                bySession.computeIfAbsent(row.get("sessionId"), k -> new ArrayList<>()).add(row);
            }

            String[] detailHeader = {"社团名称", "场次时间", "场次名称", "班级", "姓名", "手机号",
                    "角色", "出勤状态", "签到时间", "签到方式"};
            int cursor = 0;
            for (Map.Entry<Object, List<Map<String, Object>>> entry : bySession.entrySet()) {
                List<Map<String, Object>> details = entry.getValue();
                if (details.isEmpty()) {
                    continue;
                }
                Map<String, Object> first = details.get(0);
                String teamName = str(first.get("teamName"));
                String startTime = str(first.get("startTime"));
                String sessionTitle = str(first.get("sessionTitle"));

                Row title = sheet.createRow(cursor++);
                setCell(title, 0, teamName + " " + chineseTime(startTime) + "出勤"
                        + (sessionTitle.isEmpty() ? "" : "（" + sessionTitle + "）"), styles.header);

                long should = details.size(), attended = 0, late = 0, absent = 0, leave = 0;
                for (Map<String, Object> detail : details) {
                    int code = toInt(detail.get("status")) == null ? 0 : toInt(detail.get("status"));
                    if (code == 1 || code == 2) {
                        attended++;
                        if (code == 2) late++;
                    } else if (code == 3) {
                        absent++;
                    } else if (code == 4) {
                        leave++;
                    }
                }
                Row stats = sheet.createRow(cursor++);
                int c = 0;
                setCell(stats, c++, "应到 " + should, styles.body);
                setCell(stats, c++, "实到 " + attended, styles.body);
                setCell(stats, c++, "迟到 " + late, styles.body);
                setCell(stats, c++, "缺勤 " + absent, styles.body);
                setCell(stats, c++, "请假 " + leave, styles.body);
                setCell(stats, c, "出勤率 " + rateText(attended, should), styles.body);

                writeHeader(sheet, styles, detailHeader, cursor++);
                for (Map<String, Object> detail : details) {
                    Row row = sheet.createRow(cursor++);
                    CellStyle style = styles.body;
                    int code = toInt(detail.get("status")) == null ? 0 : toInt(detail.get("status"));
                    if (code == 3) style = styles.bad;
                    else if (code == 2 || code == 4) style = styles.warn;
                    int i = 0;
                    setCell(row, i++, teamName, style);
                    setCell(row, i++, chineseTime(startTime), style);
                    setCell(row, i++, sessionTitle, style);
                    setCell(row, i++, str(detail.get("className")), style);
                    setCell(row, i++, str(detail.get("nickName")), style);
                    setCell(row, i++, str(detail.get("phone")), style);
                    setCell(row, i++, roleText(detail.get("role")), style);
                    setCell(row, i++, str(detail.get("statusText")), style);
                    setCell(row, i++, str(detail.get("checkinTime")), style);
                    setCell(row, i, str(detail.get("methodText")), style);
                }
                cursor++; // 场次之间留一行空行，打印/翻阅时一眼分得清
            }
            if (cursor == 0) {
                setCell(sheet.createRow(0), 0, "所选区间没有考勤场次", styles.body);
            }
            autoSize(sheet, detailHeader.length);
            sheet.setColumnWidth(0, 22 * 256);
            workbook.write(out);
            return out.toByteArray();
        }
    }

    /** 2026-12-09 16:05:00 → 2026年12月09日16时05分 */
    private String chineseTime(String value) {
        if (value == null || value.length() < 16) {
            return str(value);
        }
        String[] day = value.substring(0, 10).split("-");
        if (day.length != 3) {
            return value;
        }
        return day[0] + "年" + day[1] + "月" + day[2] + "日"
                + value.substring(11, 13) + "时" + value.substring(14, 16) + "分";
    }

    private String roleText(Object role) {
        int code = toInt(role) == null ? 0 : toInt(role);
        if (code == 2) return "社长";
        if (code == 3) return "老师";
        return "成员";
    }

    /* ==================== 内部实现 ==================== */

    private byte[] exportReports(List<AttendanceReport> reports) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);

            Sheet summarySheet = workbook.createSheet(SHEET_SUMMARY);
            Sheet sessionStatsSheet = workbook.createSheet(SHEET_SESSION_STATS);
            Sheet memberSheet = workbook.createSheet(SHEET_MEMBER);
            Sheet sessionSheet = workbook.createSheet(SHEET_SESSION);

            writeSummarySheet(summarySheet, styles, reports);
            writeSessionStatsSheet(sessionStatsSheet, styles, reports);
            writeMemberSheet(memberSheet, styles, reports);
            writeSessionSheet(sessionSheet, styles, reports);

            workbook.write(out);
            return out.toByteArray();
        }
    }

    /** 第一层：社团汇总（每份报表一行，统计口径与场次明细实时对齐） */
    private void writeSummarySheet(Sheet sheet, Styles styles, List<AttendanceReport> reports) {
        String[] header = {"报表ID", "社团", "周期类型", "周期开始", "周期结束",
                "场次数", "成员数", "应到", "实到", "缺勤", "迟到", "请假", "出勤率", "生成时间"};
        writeHeader(sheet, styles, header);

        int rowIndex = 1;
        for (AttendanceReport report : reports) {
            List<Map<String, Object>> details = sessionDetailsOf(report);
            Map<String, Object> snapshot = parseSummary(report.getSummaryJson());
            // v1.11.1：生成快照后管理员还会手动补签/改状态，快照里的统计会过期。
            // 导出时按当前场次逐人明细重算，保证「汇总 / 场次汇总 / 场次明细」三张表口径一致；
            // 场次已被清理时才回落到快照，避免导出整张空表。
            long should = details.isEmpty() ? num(snapshot.get("shouldAttend")) : details.size();
            long attended = 0, absent = 0, late = 0, leave = 0;
            long sessions = details.isEmpty() ? num(snapshot.get("sessions"))
                    : details.stream().map(d -> d.get("sessionId")).distinct().count();
            long members = details.isEmpty() ? num(snapshot.get("members"))
                    : details.stream().map(d -> d.get("userId")).distinct().count();
            if (details.isEmpty()) {
                absent = num(snapshot.get("absent"));
                late = num(snapshot.get("late"));
                leave = num(snapshot.get("leave"));
                attended = num(snapshot.get("attended"));
            } else {
                for (Map<String, Object> detail : details) {
                    int code = toInt(detail.get("status")) == null ? 0 : toInt(detail.get("status"));
                    if (code == 1 || code == 2) {
                        attended++;
                        if (code == 2) late++;
                    } else if (code == 3) {
                        absent++;
                    } else if (code == 4) {
                        leave++;
                    }
                }
            }
            Row row = sheet.createRow(rowIndex++);
            int c = 0;
            setCell(row, c++, report.getId(), styles.body);
            setCell(row, c++, teamName(report.getTeamId()), styles.body);
            setCell(row, c++, periodTypeText(report.getPeriodType()), styles.body);
            setCell(row, c++, fmt(report.getPeriodStart()), styles.body);
            setCell(row, c++, fmt(report.getPeriodEnd()), styles.body);
            setCell(row, c++, sessions, styles.body);
            setCell(row, c++, members, styles.body);
            setCell(row, c++, should, styles.body);
            setCell(row, c++, attended, styles.body);
            setCell(row, c++, absent, styles.body);
            setCell(row, c++, late, styles.body);
            setCell(row, c++, leave, styles.body);
            setCell(row, c++, should == 0 ? "0.0%" : rateText(attended, should), styles.body);
            setCell(row, c, fmt(report.getCreateTime()), styles.body);
        }
        autoSize(sheet, header.length);
        sheet.createFreezePane(0, 1);
    }

    /** 报表当前场次逐人明细（安全调用：社团已删或场次已清时返回空表） */
    private List<Map<String, Object>> sessionDetailsOf(AttendanceReport report) {
        if (report == null || report.getTeamId() == null
                || report.getPeriodStart() == null || report.getPeriodEnd() == null) {
            return List.of();
        }
        try {
            List<Map<String, Object>> rows = reportService.sessionDetails(
                    report.getTeamId(), report.getPeriodStart(), report.getPeriodEnd());
            return rows == null ? List.of() : rows;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /**
     * 第二层：场次汇总（每份报表的每场一行，v1.11.1 新增）
     *
     * <p>用户验收要的是「精确到每一场考勤」。以前只有社团总表 + 逐人明细，
     * 想知道某场一共有多少人迟到，得自己在逐人明细里数。这里直接给出每场统计。
     */
    private void writeSessionStatsSheet(Sheet sheet, Styles styles, List<AttendanceReport> reports) {
        String[] header = {"社团", "场次编号", "场次时间", "场次名称", "成员数",
                "应到", "实到", "迟到", "缺勤", "请假", "出勤率"};
        writeHeader(sheet, styles, header);

        int rowIndex = 1;
        for (AttendanceReport report : reports) {
            Map<Object, List<Map<String, Object>>> bySession = new LinkedHashMap<>();
            for (Map<String, Object> detail : sessionDetailsOf(report)) {
                bySession.computeIfAbsent(String.valueOf(detail.get("sessionId")), k -> new ArrayList<>()).add(detail);
            }
            for (List<Map<String, Object>> rows : bySession.values()) {
                long attended = 0, late = 0, absent = 0, leave = 0;
                for (Map<String, Object> detail : rows) {
                    Integer code = toInt(detail.get("status"));
                    if (code != null && (code == 1 || code == 2)) {
                        attended++;
                        if (code == 2) late++;
                    } else if (code != null && code == 3) {
                        absent++;
                    } else if (code != null && code == 4) {
                        leave++;
                    }
                }
                Map<String, Object> first = rows.get(0);
                Row row = sheet.createRow(rowIndex++);
                int c = 0;
                setCell(row, c++, str(first.get("teamName")), styles.body);
                setCell(row, c++, str(first.get("sessionId")), styles.body);
                setCell(row, c++, str(first.get("startTime")), styles.body);
                setCell(row, c++, str(first.get("sessionTitle")), styles.body);
                setCell(row, c++, rows.size(), styles.body);
                setCell(row, c++, rows.size(), styles.body);
                setCell(row, c++, attended, styles.body);
                setCell(row, c++, late, styles.body);
                setCell(row, c++, absent, styles.body);
                setCell(row, c++, leave, styles.body);
                setCell(row, c, rateText(attended, rows.size()), styles.body);
            }
        }
        autoSize(sheet, header.length);
        sheet.createFreezePane(0, 1);
    }

    /** 第二层：成员汇总（每份报表的每个成员一行） */
    private void writeMemberSheet(Sheet sheet, Styles styles, List<AttendanceReport> reports) {
        String[] header = {"社团", "周期开始", "周期结束", "班级", "姓名", "手机号",
                "角色", "应到", "实到", "缺勤", "迟到", "请假", "出勤率"};
        writeHeader(sheet, styles, header);

        int rowIndex = 1;
        for (AttendanceReport report : reports) {
            QueryWrapper<AttendanceReportItem> query = new QueryWrapper<>();
            query.lambda().eq(AttendanceReportItem::getReportId, report.getId())
                    .orderByAsc(AttendanceReportItem::getId);
            List<AttendanceReportItem> items = reportItemMapper.selectList(query);
            Map<Long, Integer> roles = rolesOf(report.getTeamId());
            // v1.14 P2-11：成员汇总数字从当前逐人明细实时重算，不读 summary_json 快照。
            // 与「社团汇总 / 场次汇总 / 场次明细」三张表保持同一口径。
            List<Map<String, Object>> details = sessionDetailsOf(report);
            Map<Long, long[]> recomputed = new LinkedHashMap<>();
            for (Map<String, Object> d : details) {
                long uidRaw = num(d.get("userId"));
                if (uidRaw <= 0) continue;
                Long uid = uidRaw;
                long[] counts = recomputed.computeIfAbsent(uid, k -> new long[5]);
                counts[0]++; // shouldAttend
                int status = toInt(d.get("status")) == null ? 0 : toInt(d.get("status"));
                if (status == 1 || status == 2) {
                    counts[1]++; // attended
                    if (status == 2) counts[3]++; // late
                } else if (status == 3) {
                    counts[2]++; // absent
                } else if (status == 4) {
                    counts[4]++; // leave
                }
            }
            for (AttendanceReportItem item : items) {
                Row row = sheet.createRow(rowIndex++);
                int c = 0;
                setCell(row, c++, teamName(report.getTeamId()), styles.body);
                setCell(row, c++, fmt(report.getPeriodStart()), styles.body);
                setCell(row, c++, fmt(report.getPeriodEnd()), styles.body);
                setCell(row, c++, item.getClassName(), styles.body);
                setCell(row, c++, item.getNickName(), styles.body);
                setCell(row, c++, item.getPhone(), styles.body);
                setCell(row, c++, ReportService.roleText(roles.get(item.getUserId())), styles.body);
                long[] counts = recomputed.get(item.getUserId());
                long should = counts == null ? value(item.getShouldAttend()) : counts[0];
                long attended = counts == null ? value(item.getAttended()) : counts[1];
                long absent = counts == null ? value(item.getAbsent()) : counts[2];
                long late = counts == null ? value(item.getLate()) : counts[3];
                long leave = counts == null ? value(item.getLeave()) : counts[4];
                setCell(row, c++, should, styles.body);
                setCell(row, c++, attended, styles.body);
                setCell(row, c++, absent, styles.body);
                setCell(row, c++, late, styles.body);
                setCell(row, c++, leave, styles.body);
                setCell(row, c, should == 0 ? "0.0%" : rateText(attended, should), styles.body);
            }
        }
        autoSize(sheet, header.length);
        sheet.createFreezePane(0, 1);
    }

    /** 第四层：场次明细（每份报表的每场每人一行，v1.11.1 补上场次编号） */
    private void writeSessionSheet(Sheet sheet, Styles styles, List<AttendanceReport> reports) {
        String[] header = {"社团", "场次编号", "场次时间", "场次名称", "班级", "姓名", "手机号",
                "角色", "出勤状态", "签到时间", "签到方式"};
        writeHeader(sheet, styles, header);

        int rowIndex = 1;
        for (AttendanceReport report : reports) {
            if (report.getTeamId() == null) {
                continue;
            }
            List<Map<String, Object>> rows = sessionDetailsOf(report);
            for (Map<String, Object> detail : rows) {
                Row row = sheet.createRow(rowIndex++);
                int c = 0;
                setCell(row, c++, str(detail.get("teamName")), styles.body);
                setCell(row, c++, str(detail.get("sessionId")), styles.body);
                setCell(row, c++, str(detail.get("startTime")), styles.body);
                setCell(row, c++, str(detail.get("sessionTitle")), styles.body);
                setCell(row, c++, str(detail.get("className")), styles.body);
                setCell(row, c++, str(detail.get("nickName")), styles.body);
                setCell(row, c++, str(detail.get("phone")), styles.body);
                setCell(row, c++, ReportService.roleText(toInt(detail.get("role"))), styles.body);
                Cell statusCell = setCell(row, c++, str(detail.get("statusText")), styles.body);
                // 缺勤标红、迟到标黄，扫一眼就能定位问题场次
                Object status = detail.get("status");
                int code = status instanceof Number n ? n.intValue() : 0;
                if (code == 3) {
                    statusCell.setCellStyle(styles.bad);
                } else if (code == 2) {
                    statusCell.setCellStyle(styles.warn);
                }
                setCell(row, c++, str(detail.get("checkinTime")), styles.body);
                setCell(row, c, str(detail.get("methodText")), styles.body);
            }
        }
        autoSize(sheet, header.length);
        sheet.createFreezePane(0, 1);
    }

    /* ==================== 表格工具 ==================== */

    private void writeHeader(Sheet sheet, Styles styles, String[] header) {
        writeHeader(sheet, styles, header, 0);
    }

    private void writeHeader(Sheet sheet, Styles styles, String[] header, int rowIndex) {
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < header.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(header[i]);
            cell.setCellStyle(styles.header);
        }
    }

    private Cell setCell(Row row, int index, String value, CellStyle style) {
        Cell cell = row.createCell(index);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
        return cell;
    }

    private Cell setCell(Row row, int index, long value, CellStyle style) {
        Cell cell = row.createCell(index);
        cell.setCellValue(value);
        cell.setCellStyle(style);
        return cell;
    }

    private void autoSize(Sheet sheet, int columns) {
        for (int i = 0; i < columns; i++) {
            sheet.setColumnWidth(i, 18 * 256);
        }
    }

    private Map<String, Object> parseSummary(String json) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return result;
        }
        // summary_json 是 {sessions=3, members=20, ...} 这种简单 key=value，
        // 不引入 JSON 库，按逗号与等号切即可
        String body = json.trim();
        if (body.startsWith("{") && body.endsWith("}")) {
            body = body.substring(1, body.length() - 1);
        }
        for (String pair : body.split(",")) {
            String[] kv = pair.split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            String key = kv[0].trim().replace("\"", "");
            String raw = kv[1].trim().replace("\"", "");
            try {
                result.put(key, Long.parseLong(raw));
            } catch (NumberFormatException e) {
                try {
                    result.put(key, Double.parseDouble(raw));
                } catch (NumberFormatException ignored) {
                    result.put(key, raw);
                }
            }
        }
        return result;
    }

    private String teamName(Long teamId) {
        if (teamId == null) {
            return "";
        }
        Team team = teamService.getById(teamId);
        return team == null ? ("社团 " + teamId) : team.getName();
    }

    private String periodTypeText(String type) {
        if (type == null) {
            return "";
        }
        switch (type) {
            case "daily":
                return "日报";
            case "weekly":
                return "周报";
            case "monthly":
                return "月报";
            case "custom":
                return "自定义";
            default:
                return type;
        }
    }

    private String fmt(Date date) {
        if (date == null) {
            return "";
        }
        return LocalDateTime.ofInstant(date.toInstant(), ZONE).format(DATE_TIME);
    }

    private long num(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private long value(Integer number) {
        return number == null ? 0L : number.longValue();
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private Integer toInt(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private String rateText(long attended, long should) {
        return String.format(java.util.Locale.ROOT, "%.1f%%", attended * 100.0 / should);
    }

    private String rateText(Double rate) {
        return String.format(java.util.Locale.ROOT, "%.1f%%", rate);
    }

    /** 复用同一套样式，避免每行都新建 CellStyle（POI 有 64000 上限） */
    private static final class Styles {
        private final CellStyle header;
        private final CellStyle body;
        private final CellStyle bad;
        private final CellStyle warn;

        private Styles(XSSFWorkbook workbook) {
            Font bold = workbook.createFont();
            bold.setBold(true);
            bold.setColor(IndexedColors.WHITE.getIndex());

            header = workbook.createCellStyle();
            header.setFont(bold);
            header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            header.setAlignment(HorizontalAlignment.CENTER);
            header.setVerticalAlignment(VerticalAlignment.CENTER);
            header.setBorderBottom(BorderStyle.THIN);

            body = workbook.createCellStyle();
            body.setVerticalAlignment(VerticalAlignment.CENTER);

            bad = workbook.createCellStyle();
            bad.cloneStyleFrom(body);
            bad.setFillForegroundColor(IndexedColors.ROSE.getIndex());
            bad.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            warn = workbook.createCellStyle();
            warn.cloneStyleFrom(body);
            warn.setFillForegroundColor(IndexedColors.LEMON_CHIFFON.getIndex());
            warn.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
    }
}
