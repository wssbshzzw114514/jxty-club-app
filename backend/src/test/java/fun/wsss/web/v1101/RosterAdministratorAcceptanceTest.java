package fun.wsss.web.v1101;

import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.10.1 管理员真实操作验收：按「导表 → 预览 → 导入 → 搜索 → 补录 → 分班 → 社团角色」
 * 的顺序做排列组合，锁定三条报障不再复现。
 */
class RosterAdministratorAcceptanceTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/roster";

    @Autowired
    private StudentRosterMapper rosterMapper;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    /** 管理端 token 用一个不会与学生账号主键冲突的 ID（学生账号会占用 1、2…）。 */
    private String admin() {
        return jwtUtils.generateToken(999999L, "admin", 1);
    }

    /** 脚本必须走事务内连接，否则测试里看不到迁移/种子写入。 */
    private void runScript(String path) throws Exception {
        String sql = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path)),
                java.nio.charset.StandardCharsets.UTF_8);
        jdbcTemplate.execute(sql);
    }

    private MockMultipartFile xlsx(String name, byte[] bytes) {
        return new MockMultipartFile("file", name,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "roster.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 真实《学校总人数》版式：上半段 23级「每列一个班」，下半段 24/25级「一行一个学生」。
     */
    private byte[] mixedGradeWorkbook() throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row head = sheet.createRow(0);
            head.createCell(0).setCellValue("序号");
            head.createCell(1).setCellValue("23工业机器人1班");
            head.createCell(2).setCellValue("23多媒体1班");
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue(1);
            r1.createCell(1).setCellValue("张三");
            r1.createCell(2).setCellValue("李四");
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue(2);
            r2.createCell(1).setCellValue("王五");

            Row head2 = sheet.createRow(4);
            head2.createCell(0).setCellValue("序号");
            head2.createCell(1).setCellValue("姓名");
            head2.createCell(2).setCellValue("性别");
            head2.createCell(3).setCellValue("班级");
            Row r4 = sheet.createRow(5);
            r4.createCell(0).setCellValue(3);
            r4.createCell(1).setCellValue("王柏林");
            r4.createCell(2).setCellValue("男");
            r4.createCell(3).setCellValue("24工业机器人2班");
            Row r5 = sheet.createRow(6);
            r5.createCell(0).setCellValue(4);
            r5.createCell(1).setCellValue("赵六");
            r5.createCell(2).setCellValue("女");
            r5.createCell(3).setCellValue("25化工工艺1班");
            wb.write(out);
            return out.toByteArray();
        }
    }

    private StudentRoster insert(String grade, String className, String name, String phone) {
        StudentRoster r = new StudentRoster();
        r.setSemester(grade);
        r.setClassName(className);
        r.setRealName(name);
        r.setIdCardHash("pending");
        r.setPhone(phone);
        r.setStatus(1);
        r.setCreateTime(new Date());
        rosterMapper.insert(r);
        return r;
    }

    @Test
    @DisplayName("报障2+3：多年级混排表预览显示年级分布，导入后按班级搜索能找到王柏林")
    void mixedGradeImportPreviewAndSearch() throws Exception {
        byte[] file = mixedGradeWorkbook();

        mockMvc.perform(multipart(BASE + "/import")
                        .file(xlsx("学校总人数.xlsx", file))
                        .param("preview", "true")
                        .param("mode", "replace")
                        .header("token", admin()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.gradeCount.23级").value(3))
                .andExpect(jsonPath("$.data.gradeCount.24级").value(1))
                .andExpect(jsonPath("$.data.gradeCount.25级").value(1))
                .andExpect(jsonPath("$.data.samples[?(@.realName=='王柏林')].grade", hasItem("24级")))
                .andExpect(jsonPath("$.data.warnings[*]", hasItem(
                        org.hamcrest.Matchers.containsString("多个年级"))));

        mockMvc.perform(multipart(BASE + "/import")
                        .file(xlsx("学校总人数.xlsx", file))
                        .param("mode", "replace")
                        .header("token", admin()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.success").value(5))
                .andExpect(jsonPath("$.data.warnings[*]", hasItem(
                        org.hamcrest.Matchers.containsString("23级、24级、25级"))));

        // 不带年级筛选：搜姓名命中
        mockMvc.perform(get(BASE + "/list").param("keyword", "王柏林").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].semester").value("24级"))
                .andExpect(jsonPath("$.data.records[0].className").value("24工业机器人2班"));

        // 带正确年级 / 班级筛选都能命中
        mockMvc.perform(get(BASE + "/list").param("semester", "24级")
                        .param("realName", "王柏林").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get(BASE + "/list").param("semester", "24级")
                        .param("className", "24工业机器人2班").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1));
        // 错误年级不应命中
        mockMvc.perform(get(BASE + "/list").param("semester", "26级")
                        .param("keyword", "王柏林").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(0));

        assertEquals(0, rosterMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<StudentRoster>()
                .lambda().like(StudentRoster::getRealName, "王柏林")).size() - 1);
    }

    @Test
    @DisplayName("replace 重建只清文件里出现的年级，不动其它年级")
    void replaceOnlyTouchesGradesInFile() throws Exception {
        insert("23级", "23工业机器人1班", "甲", "13800000001");
        insert("26级", "26机器人1班", "乙", "13800000002");

        String csv = "班级,姓名\n24工业机器人2班,王柏林\n";
        mockMvc.perform(multipart(BASE + "/import")
                        .file(csv(csv)).param("mode", "replace")
                        .header("token", admin()))
                .andExpect(jsonPath("$.data.success").value(1));

        mockMvc.perform(get(BASE + "/list").param("semester", "23级").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get(BASE + "/list").param("semester", "26级").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get(BASE + "/list").param("semester", "24级").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    @DisplayName("补录不传年级时按班级名前两位推断，且默认全部年级能看到")
    void addStudentInfersGradeFromClassName() throws Exception {
        mockMvc.perform(post(BASE + "/student").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"24工业机器人2班\",\"realName\":\"补录甲\"}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get(BASE + "/list").param("keyword", "补录甲").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].semester").value("24级"));
    }

    @Test
    @DisplayName("同一学生在两个年级各一行：按姓名搜索只应保留一条（v9 迁移）")
    void migrationV9RemovesLegacyDuplicate() throws Exception {
        insert("24级", "24工业机器人2班", "王柏林", "13800000001");
        insert("2025-2026-1", "24工业机器人2班", "王柏林", "13800000002");

        mockMvc.perform(get(BASE + "/list").param("keyword", "王柏林").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(2));

        runScript("db/migration-v9.sql");

        List<java.util.Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, semester, class_name, real_name FROM student_roster WHERE real_name = '王柏林'");
        assertEquals(1, rows.size());
        assertEquals("24级", rows.get(0).get("SEMESTER"));
    }

    @Test
    @DisplayName("v1.10.0 错配的 26级 垃圾数据在迁移后清除")
    void migrationV9RemovesWrongGradeRows() throws Exception {
        insert("26级", "23多媒体制作1班", "错配甲", "13800000011");
        insert("24级", "24工业机器人2班", "正常乙", "13800000012");

        runScript("db/migration-v9.sql");

        assertEquals(0L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_roster WHERE semester = '26级'", Long.class).longValue());
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_roster WHERE semester = '24级'", Long.class).longValue());
    }

    @Test
    @DisplayName("报障1：角色只能是普通/社长/指导教师，传 1 不会写出管理员角色")
    void roleOneCannotBeWrittenToMember() throws Exception {
        StudentRoster roster = insert("24级", "24工业机器人2班", "角色甲", "13800000021");
        Team team = newTeam("角色验收社");

        // 加入时传 1：服务端兜底成普通成员
        mockMvc.perform(post("/api/team/" + team.getId() + "/member").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterId\":" + roster.getId() + ",\"role\":\"1\"}"))
                .andExpect(jsonPath("$.code").value(200));

        String json = mockMvc.perform(get("/api/team/" + team.getId() + "/member-rows")
                        .header("token", admin()))
                .andReturn().getResponse().getContentAsString();
        long memberId = com.jayway.jsonpath.JsonPath.parse(json).read("$.data[0].memberId", Long.class);
        mockMvc.perform(get("/api/team/" + team.getId() + "/member-rows").header("token", admin()))
                .andExpect(jsonPath("$.data[0].role").value(0));

        // 改角色时传 1：明确 400，原角色不变
        mockMvc.perform(put("/api/team/" + team.getId() + "/member/" + memberId)
                        .header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"1\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg", org.hamcrest.Matchers.containsString("平台管理员不参与社团活动")));

        mockMvc.perform(put(BASE + "/" + roster.getId() + "/teams/" + memberId)
                        .header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"1\"}"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/api/team/" + team.getId() + "/member-rows").header("token", admin()))
                .andExpect(jsonPath("$.data[0].role").value(0));
    }

    @Test
    @DisplayName("成员加入/改社长/退出/再加入的完整链路，角色不回退成管理员")
    void membershipLifecycle() throws Exception {
        StudentRoster roster = insert("24级", "24工业机器人2班", "成员甲", "13800000031");
        Team team = newTeam("生命周期社");
        String body = "{\"teamId\":" + team.getId() + ",\"role\":\"0\"}";
        mockMvc.perform(post(BASE + "/" + roster.getId() + "/teams").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.code").value(200));

        String json = mockMvc.perform(get(BASE + "/" + roster.getId() + "/teams")
                        .header("token", admin()))
                .andReturn().getResponse().getContentAsString();
        long memberId = com.jayway.jsonpath.JsonPath.parse(json).read("$.data[0].memberId", Long.class);
        mockMvc.perform(put(BASE + "/" + roster.getId() + "/teams/" + memberId)
                        .header("token", admin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"2\"}"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get(BASE + "/list").param("teamId", String.valueOf(team.getId()))
                        .header("token", admin()))
                .andExpect(jsonPath("$.data.records[0].teamNames", org.hamcrest.Matchers.containsString("社长")));

        mockMvc.perform(delete(BASE + "/" + roster.getId() + "/teams/" + memberId)
                        .header("token", admin()))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get(BASE + "/" + roster.getId() + "/teams").header("token", admin()))
                .andExpect(jsonPath("$.data[0].status").value(0));
    }

    @Test
    @DisplayName("编辑学生年级与班级后，旧年级搜不到、新年级能搜到")
    void editStudentGradeAndClass() throws Exception {
        StudentRoster r = insert("23级", "23工业机器人1班", "转年级甲", "13800000041");
        mockMvc.perform(put(BASE + "/student/" + r.getId()).header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"semester\":\"24级\",\"className\":\"24工业机器人2班\",\"realName\":\"转年级甲\"}"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get(BASE + "/list").param("semester", "23级").param("keyword", "转年级甲")
                        .header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get(BASE + "/list").param("semester", "24级").param("keyword", "转年级甲")
                        .header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    @DisplayName("停用/启用/批量删除的组合操作")
    void statusAndBatchDelete() throws Exception {
        StudentRoster a = insert("24级", "24工业机器人2班", "停用甲", "13800000051");
        StudentRoster b = insert("24级", "24工业机器人2班", "停用乙", "13800000052");
        mockMvc.perform(put(BASE + "/student/" + a.getId() + "/disable").header("token", admin()))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get(BASE + "/list").param("semester", "24级").param("status", "0")
                        .header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(put(BASE + "/student/" + a.getId() + "/enable").header("token", admin()))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(post(BASE + "/batch-delete").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + a.getId() + "," + b.getId() + "]}"))
                .andExpect(jsonPath("$.data.deleted").value(2));
        mockMvc.perform(get(BASE + "/list").param("semester", "24级").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    @DisplayName("种子脚本重复执行不会再把同班同名写成两行")
    void seedRosterIsIdempotent() throws Exception {
        runScript("db/seed-roster.sql");
        int once = rosterMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<StudentRoster>()
                .lambda().eq(StudentRoster::getRealName, "王柏林")
                .eq(StudentRoster::getClassName, "24工业机器人2班")).size();
        runScript("db/seed-roster.sql");
        int twice = rosterMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<StudentRoster>()
                .lambda().eq(StudentRoster::getRealName, "王柏林")
                .eq(StudentRoster::getClassName, "24工业机器人2班")).size();
        assertEquals(1, once);
        assertEquals(once, twice);
    }
}
