package fun.wsss.web.v111;

import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.report.entity.AttendanceReport;
import fun.wsss.web.report.entity.AttendanceReportItem;
import fun.wsss.web.report.mapper.AttendanceReportItemMapper;
import fun.wsss.web.report.mapper.AttendanceReportMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.text.SimpleDateFormat;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.11 报表落地增强：场次逐人明细、三层 xlsx 导出、批量导出/删除、
 * 个人考勤档案、连续缺勤预警。
 *
 * <p>用固定的历史时间窗（2026-05-01 ~ 2026-05-31）造数据，避免「刚刚生成的场次
 * 还在进行中」这类边界把统计口径搅乱。
 */
class ReportLandingTest extends AbstractIntegrationTest {

    private static final String REPORT = "/api/report";
    private static final String FROM = "2026-05-01";
    private static final String TO = "2026-05-31";

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    @Autowired
    private AttendanceRecordMapper recordMapper;

    @Autowired
    private AttendanceReportMapper reportMapper;

    @Autowired
    private AttendanceReportItemMapper reportItemMapper;

    /** 场次 code 上有唯一索引，每场给不同的签到码 */
    private int codeSeq = 0;

    private Long teamId;
    private Long presidentId;
    private Long studentA;
    private Long studentB;
    private Long studentC;

    private String admin() {
        // 用一个不会与学生账号主键冲突的 ID，避免 AdminPermissionCache 把人当成学生
        return token(990011L, 1);
    }

    private Date at(String ymdhm) throws Exception {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm").parse(ymdhm);
    }

    @BeforeEach
    void setup() throws Exception {
        presidentId = newUser("v111_president", "社长甲").getUserId();
        studentA = newUser("v111_stu_a", "学生甲").getUserId();
        studentB = newUser("v111_stu_b", "学生乙").getUserId();
        studentC = newUser("v111_stu_c", "学生丙").getUserId();
        teamId = newTeam("v1.11 报表社").getId();
        // 入社时间必须早于场次时间，否则按「加入期间应到」口径这些场次会被整体跳过
        Date joined = at("2026-01-01 00:00");
        member(teamId, presidentId, 2, joined);
        member(teamId, studentA, 0, joined);
        member(teamId, studentB, 0, joined);
        member(teamId, studentC, 0, joined);

        // 三场：5-10 / 5-17 / 5-24
        Long s1 = session("第一次例会", at("2026-05-10 14:00"), at("2026-05-10 16:00"), presidentId);
        Long s2 = session("第二次例会", at("2026-05-17 14:00"), at("2026-05-17 16:00"), presidentId);
        Long s3 = session("第三次例会", at("2026-05-24 14:00"), at("2026-05-24 16:00"), presidentId);

        // 学生甲：三场全出勤
        record(s1, studentA, 1, at("2026-05-10 14:02"));
        record(s2, studentA, 1, at("2026-05-17 14:01"));
        record(s3, studentA, 2, at("2026-05-24 14:20"));
        // 社长甲：三场全出勤（不然他会被当成"从未出勤"混进缺勤预警名单）
        record(s1, presidentId, 1, at("2026-05-10 14:00"));
        record(s2, presidentId, 1, at("2026-05-17 14:00"));
        record(s3, presidentId, 1, at("2026-05-24 14:00"));
        // 学生乙：第一场迟到，后面两场没来（连续缺勤 2）
        record(s1, studentB, 1, at("2026-05-10 14:05"));
        // 学生丙：三场全缺勤
    }

    private void member(Long teamId, Long userId, int role, Date joinTime) {
        fun.wsss.web.member.entity.Member member = new fun.wsss.web.member.entity.Member();
        member.setTeamId(teamId);
        member.setUserId(userId);
        member.setRole(role);
        member.setStatus(1);
        member.setJoinTime(joinTime);
        memberService.save(member);
    }

    private Long session(String title, Date start, Date end, Long creatorId) {
        AttendanceSession session = new AttendanceSession();
        session.setTeamId(teamId);
        session.setTitle(title);
        session.setCreatorId(creatorId);
        session.setStartTime(start);
        session.setEndTime(end);
        session.setLateMinutes(5);
        session.setCode(String.format("%06d", ++codeSeq));
        session.setStatus(0);
        session.setCreateTime(start);
        sessionMapper.insert(session);
        return session.getId();
    }

    private void record(Long sessionId, Long userId, int status, Date checkinTime) {
        AttendanceRecord record = new AttendanceRecord();
        record.setSessionId(sessionId);
        record.setUserId(userId);
        record.setStatus(status);
        record.setMethod("code");
        record.setCheckinTime(checkinTime);
        recordMapper.insert(record);
    }

    /** 造一份报表快照（含成员汇总明细），供导出与批量导出测试使用 */
    private Long report(String periodStart, String periodEnd) throws Exception {
        AttendanceReport report = new AttendanceReport();
        report.setTeamId(teamId);
        report.setPeriodType("monthly");
        report.setPeriodStart(at(periodStart + " 00:00"));
        report.setPeriodEnd(at(periodEnd + " 23:59"));
        report.setSummaryJson("{sessions=3, members=4}");
        report.setCreateTime(new Date());
        reportMapper.insert(report);

        String[][] members = {
                {"社长甲", String.valueOf(presidentId), "3", "3", "0", "0"},
                {"学生甲", String.valueOf(studentA), "3", "3", "0", "0"},
                {"学生乙", String.valueOf(studentB), "3", "1", "2", "0"},
                {"学生丙", String.valueOf(studentC), "3", "0", "3", "0"}
        };
        for (String[] m : members) {
            AttendanceReportItem item = new AttendanceReportItem();
            item.setReportId(report.getId());
            item.setUserId(Long.parseLong(m[1]));
            item.setNickName(m[0]);
            item.setClassName("24计算机1班");
            item.setPhone("13800000000");
            item.setShouldAttend(Integer.parseInt(m[2]));
            item.setAttended(Integer.parseInt(m[3]));
            item.setAbsent(Integer.parseInt(m[4]));
            item.setLate(0);
            item.setLeave(Integer.parseInt(m[5]));
            item.setRate(item.getShouldAttend() == 0 ? 0.0 : item.getAttended() * 100.0 / item.getShouldAttend());
            reportItemMapper.insert(item);
        }
        return report.getId();
    }

    @Test
    @DisplayName("场次逐人明细：缺勤的人也要出现，状态编码与汇总口径一致")
    void sessionDetailsCoversAbsentMembers() throws Exception {
        mockMvc.perform(get(REPORT + "/session-details")
                        .header("token", admin())
                        .param("teamId", String.valueOf(teamId))
                        .param("from", FROM)
                        .param("to", TO))
                .andExpect(jsonPath("$.code").value(200))
                // 3 场 × 4 人（含社长）= 12 行，缺勤的人不会因为"没有签到记录"被漏掉
                .andExpect(jsonPath("$.data.length()").value(12))
                .andExpect(jsonPath("$.data[?(@.nickName=='学生丙')].statusText").value(
                        org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("缺勤"))))
                .andExpect(jsonPath("$.data[?(@.nickName=='学生甲')].statusText").value(
                        org.hamcrest.Matchers.hasItem("迟到")));
    }

    @Test
    @DisplayName("单份导出：xlsx 含社团汇总 / 场次汇总 / 成员汇总 / 场次明细四张 sheet")
    void exportOneProducesThreeSheets() throws Exception {
        Long id = report("2026-05-01", "2026-05-31");
        MvcResult result = mockMvc.perform(get(REPORT + "/" + id + "/export")
                        .header("token", admin()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn();
        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertTrue(bytes.length > 0, "导出的 xlsx 不应为空");

        try (org.apache.poi.ss.usermodel.Workbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            org.junit.jupiter.api.Assertions.assertEquals(4, wb.getNumberOfSheets());
            org.junit.jupiter.api.Assertions.assertEquals("社团汇总", wb.getSheetName(0));
            org.junit.jupiter.api.Assertions.assertEquals("场次汇总", wb.getSheetName(1));
            org.junit.jupiter.api.Assertions.assertEquals("成员汇总", wb.getSheetName(2));
            org.junit.jupiter.api.Assertions.assertEquals("场次明细", wb.getSheetName(3));
            // v1.11.1：每场单独一行；测试 fixture 有三场，所以表头 + 3 行
            org.junit.jupiter.api.Assertions.assertEquals(4, wb.getSheetAt(1).getLastRowNum() + 1);
            // 场次明细 12 行数据 + 1 行表头
            org.junit.jupiter.api.Assertions.assertEquals(13, wb.getSheetAt(3).getLastRowNum() + 1);
        }
    }

    @Test
    @DisplayName("批量导出：多份报表合并到一个 xlsx，文件名带份数")
    void batchExportMergesReports() throws Exception {
        Long a = report("2026-05-01", "2026-05-31");
        Long b = report("2026-04-01", "2026-04-30");
        MvcResult result = mockMvc.perform(post(REPORT + "/batch-export")
                        .header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + a + "," + b + "]}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn();
        byte[] bytes = result.getResponse().getContentAsByteArray();
        try (org.apache.poi.ss.usermodel.Workbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(bytes))) {
            // 四张 sheet 把两份报表合并在一起（社团列区分），不是每份各来一套
            org.junit.jupiter.api.Assertions.assertEquals(4, wb.getNumberOfSheets());
            // 社团汇总：表头 + 2 份报表
            org.junit.jupiter.api.Assertions.assertEquals(3, wb.getSheetAt(0).getLastRowNum() + 1);
        }
    }

    @Test
    @DisplayName("批量删除报表快照：删掉选中的，没选中的保留")
    void batchDeleteReports() throws Exception {
        Long a = report("2026-05-01", "2026-05-31");
        Long b = report("2026-04-01", "2026-04-30");
        Long c = report("2026-03-01", "2026-03-31");
        mockMvc.perform(post(REPORT + "/batch-delete")
                        .header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + a + "," + b + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.deleted").value(2));
        org.junit.jupiter.api.Assertions.assertNotNull(reportMapper.selectById(c), "未选中的报表应保留");
    }

    @Test
    @DisplayName("个人考勤档案：按姓名查人，缺勤场次也列出来，并给出区间汇总")
    void personProfileIncludesAbsence() throws Exception {
        mockMvc.perform(get(REPORT + "/person-profile")
                        .header("token", admin())
                        .param("keyword", "学生丙")
                        .param("from", FROM)
                        .param("to", TO))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.persons.length()").value(1))
                // 三场都缺勤，三条都要出现（这是"我明明来了"申诉时最需要看的）
                .andExpect(jsonPath("$.data.records.length()").value(3))
                .andExpect(jsonPath("$.data.records[0].statusText").value("缺勤"))
                .andExpect(jsonPath("$.data.summary.absent").value(3))
                .andExpect(jsonPath("$.data.summary.attended").value(0));
    }

    @Test
    @DisplayName("个人考勤档案：关键字为空时直接报错，不做全表扫描")
    void personProfileRequiresKeyword() throws Exception {
        mockMvc.perform(get(REPORT + "/person-profile")
                        .header("token", admin())
                        .param("keyword", " ")
                        .param("from", FROM)
                        .param("to", TO))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("请输入姓名、手机号或班级"));
    }

    @Test
    @DisplayName("连续缺勤预警：学生丙 3 场全缺进榜，学生甲全勤不进榜")
    void absenceWarningListsStreak() throws Exception {
        mockMvc.perform(get(REPORT + "/absence-warning")
                        .header("token", admin())
                        .param("teamId", String.valueOf(teamId))
                        .param("from", FROM)
                        .param("to", TO)
                        .param("minStreak", "3"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].nickName").value("学生丙"))
                .andExpect(jsonPath("$.data[0].streak").value(3))
                .andExpect(jsonPath("$.data[0].totalSessions").value(3));
    }

    @Test
    @DisplayName("连续缺勤预警：阈值调到 2 时学生乙也进榜（最近两场没来，更早一场迟到算出勤）")
    void absenceWarningRespectsThreshold() throws Exception {
        mockMvc.perform(get(REPORT + "/absence-warning")
                        .header("token", admin())
                        .param("teamId", String.valueOf(teamId))
                        .param("from", FROM)
                        .param("to", TO)
                        .param("minStreak", "2"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].nickName").value("学生丙"))
                .andExpect(jsonPath("$.data[1].nickName").value("学生乙"))
                .andExpect(jsonPath("$.data[1].streak").value(2));
    }
}
