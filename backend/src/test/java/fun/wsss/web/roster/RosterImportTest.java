package fun.wsss.web.roster;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 花名册：CSV 导入（replace/append、逐行校验错误明细）、班级/姓名公开下拉、权限。
 */
class RosterImportTest extends AbstractIntegrationTest {

    private static final String SEMESTER = "2099-2100-1";

    @Autowired
    private StudentRosterMapper studentRosterMapper;

    private MockMultipartFile csv(String name, String content) {
        // 显式 UTF-8：测试 JVM 的平台默认字符集可能是 GBK
        return new MockMultipartFile("file", name, "text/csv", content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void importCsvReplaceReturnsErrorDetails() throws Exception {
        String csv = "班级,姓名,身份证号,手机号\n"
                + "计算机2401,张三,360101200001010011,13800000001\n"
                + "计算机2401,李四,360101200001010022,13800000002\n"
                + "计算机2402,王五,bad-id-card,13800000003\n"
                + ",赵六,360101200001010033,13800000004\n";
        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv("roster.csv", csv))
                        .param("mode", "replace")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(4))
                // v2.1.2 S-03：replace 预检发现坏行时整批取消，不先清空原花名册
                .andExpect(jsonPath("$.data.success").value(0))
                .andExpect(jsonPath("$.data.failed").value(2))
                .andExpect(jsonPath("$.data.errors[0].row").value(4))
                .andExpect(jsonPath("$.data.errors[0].msg").value("身份证号格式不正确"))
                .andExpect(jsonPath("$.data.warnings[*]",
                        org.hamcrest.Matchers.hasItem(
                                org.hamcrest.Matchers.containsString("原有花名册未被改动"))));
    }

    @Test
    void genderIsDerivedFromIdCard() {
        org.assertj.core.api.Assertions.assertThat(RosterUtils.genderFromIdCard("360101200001010011")).isEqualTo("男");
        org.assertj.core.api.Assertions.assertThat(RosterUtils.genderFromIdCard("360101200001010022")).isEqualTo("女");
        org.assertj.core.api.Assertions.assertThat(RosterUtils.genderFromIdCard("110101900101001")).isEqualTo("男");
        org.assertj.core.api.Assertions.assertThat(RosterUtils.genderFromIdCard("bad")).isEmpty();
    }

    @Test
    void importCsvFillsGenderFromIdCard() throws Exception {
        String csv = "班级,姓名,性别,身份证号,手机号\n"
                + "计算机2401,张三,女,360101200001010011,13800000001\n"
                + "计算机2401,李四,男,360101200001010022,13800000002\n";
        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv("roster.csv", csv))
                        .param("mode", "replace")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(2));

        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda().eq(StudentRoster::getSemester, SEMESTER);
        java.util.Map<String, String> genderByName = new java.util.HashMap<>();
        for (StudentRoster row : studentRosterMapper.selectList(query)) {
            genderByName.put(row.getRealName(), row.getGender());
        }
        org.assertj.core.api.Assertions.assertThat(genderByName.get("张三")).isEqualTo("男");
        org.assertj.core.api.Assertions.assertThat(genderByName.get("李四")).isEqualTo("女");
    }

    @Test
    void importCsvAppendSkipsDuplicates() throws Exception {
        String csv = "计算机2401,张三,360101200001010011,13800000001\n";
        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv("roster.csv", csv))
                        .param("mode", "append")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(1));

        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv("roster.csv", csv))
                        .param("mode", "append")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(0))
                .andExpect(jsonPath("$.data.failed").value(1))
                .andExpect(jsonPath("$.data.errors[0].msg").value("该学期下已存在相同班级姓名的学生"));
    }

    @Test
    void replaceModeRebuildsSemester() throws Exception {
        String csv = "计算机2401,张三,360101200001010011,13800000001\n";
        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv("roster.csv", csv))
                        .param("mode", "replace")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(1));
        // replace 同文件再来一次：旧数据被清空重建，仍然成功 1 条（而非"已存在"）
        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv("roster.csv", csv))
                        .param("mode", "replace")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(1))
                .andExpect(jsonPath("$.data.failed").value(0));
    }

    @Test
    void classesAndNamesArePublicAndHideIdCard() throws Exception {
        StudentRoster roster = new StudentRoster();
        roster.setSemester(SEMESTER);
        roster.setClassName("机电2401");
        roster.setRealName("小明");
        roster.setIdCardHash(RosterUtils.hashIdCard("360101200001010044"));
        roster.setPhone("13800000099");
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        studentRosterMapper.insert(roster);

        // 游客可访问（登录前选班级/姓名）
        mockMvc.perform(get("/api/roster/classes").param("semester", SEMESTER))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.classes[0]").value("机电2401"));

        mockMvc.perform(get("/api/roster/names")
                        .param("className", "机电2401")
                        .param("semester", SEMESTER))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$..realName").doesNotExist())
                .andExpect(jsonPath("$.data[0]").value("小明"));
    }

    @Test
    void detailShowsMaskedIdCardOnly() throws Exception {
        String csv = "计算机2401,张三,360101200001010011,13800000001\n";
        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv("roster.csv", csv))
                        .param("mode", "replace")
                        .param("semester", SEMESTER)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(1));

        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda().eq(StudentRoster::getSemester, SEMESTER).eq(StudentRoster::getRealName, "张三");
        StudentRoster row = studentRosterMapper.selectOne(query);
        org.assertj.core.api.Assertions.assertThat(row.getIdCardMask()).isEqualTo("360***********0011");

        mockMvc.perform(get("/api/roster/" + row.getId()).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.hasIdCard").value(true))
                .andExpect(jsonPath("$.data.idCardMask").value("360***********0011"))
                .andExpect(jsonPath("$.data.idCardHash").doesNotExist());
    }

    @Test
    void importRequiresAdmin() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "roster.csv",
                "text/csv", "计算机2401,张三,360101200001010011,13800000005".getBytes());
        mockMvc.perform(multipart("/api/roster/import")
                        .file(file)
                        .param("semester", SEMESTER)
                        .header("token", token(99L, 0)))
                .andExpect(jsonPath("$.code").value(403));
    }
}
