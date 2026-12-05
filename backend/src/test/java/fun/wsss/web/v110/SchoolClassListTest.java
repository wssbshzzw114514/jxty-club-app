package fun.wsss.web.v110;

import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.10 需求 5：学期改成「年级」+ 班级名单由学校统一维护。
 *
 * <p>锁定的行为：
 * <ol>
 *   <li>年级列表只写「23级 / 24级」这类词，不再出现 2025-2026-1；</li>
 *   <li>班级必须先进「班级名单」，补录学生只能从名单里选；</li>
 *   <li>班级名单支持导入 Excel / CSV，重复导入幂等；</li>
 *   <li>班里还有学生时不允许删班级（避免花名册出现孤儿班级）。</li>
 * </ol>
 */
class SchoolClassListTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/roster";

    @Autowired
    private StudentRosterMapper rosterMapper;

    private StudentRoster insertRoster(String grade, String className, String realName, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester(grade);
        roster.setClassName(className);
        roster.setRealName(realName);
        roster.setIdCardHash(RosterUtils.hashIdCard("36010120060606" + phone.substring(phone.length() - 4)));
        roster.setStatus(1);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    private long createClass(String grade, String name) throws Exception {
        String response = mockMvc.perform(post(BASE + "/class-list").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grade\":\"" + grade + "\",\"name\":\"" + name + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.parse(response).read("$.data.id", Long.class);
    }

    @Test
    void gradesUseSchoolWordsAndCountClasses() throws Exception {
        createClass("26级", "26化工工艺1班");
        createClass("26级", "26数控技术1班");
        insertRoster("26级", "26化工工艺1班", "年级甲", "13600001111");

        mockMvc.perform(get(BASE + "/grades").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.grades[*].grade", hasItem("26级")))
                // v1.10.2：筛选器按花名册实时统计——只有 1 个班实际有学生
                .andExpect(jsonPath("$.data.grades[?(@.grade=='26级')].classCount", hasItem(1)))
                .andExpect(jsonPath("$.data.grades[?(@.grade=='26级')].studentCount", hasItem(1)))
                // 绝不能回退成 2025-2026-1 这种学期写法
                .andExpect(jsonPath("$.data.grades[*].grade", org.hamcrest.Matchers.not(hasItem("2025-2026-1"))));

        // 班级名单视角：已维护但暂无学生的班级也要统计进来
        mockMvc.perform(get(BASE + "/grades").param("source", "class").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.grades[?(@.grade=='26级')].classCount", hasItem(2)));
    }

    @Test
    void duplicateClassIsRejectedWithChineseMessage() throws Exception {
        createClass("26级", "26化工工艺1班");
        mockMvc.perform(post(BASE + "/class-list").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grade\":\"26级\",\"name\":\"26化工工艺1班\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("该年级下已存在班级「26化工工艺1班」"));
    }

    @Test
    void studentCanOnlyBeAddedToRegisteredClass() throws Exception {
        createClass("26级", "26化工工艺1班");

        // 名单里没有的班级 → 拒绝，避免同一班出现好几种写法
        mockMvc.perform(post(BASE + "/student").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"semester\":\"26级\",\"className\":\"26化工二班\",\"realName\":\"张三\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("班级「26化工二班」不在班级名单里，请先在「班级名单」中导入或新增该班级"));

        // 名单里的班级 → 正常补录
        mockMvc.perform(post(BASE + "/student").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"semester\":\"26级\",\"className\":\"26化工工艺1班\",\"realName\":\"李四\"}"))
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void gradeWithoutListAutoRegistersInsteadOfBlocking() throws Exception {
        // 尚未维护名单的年级不能把管理员卡住（上线初期历史数据要能继续补录）
        mockMvc.perform(post(BASE + "/student").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"semester\":\"27级\",\"className\":\"27新能源1班\",\"realName\":\"王五\"}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get(BASE + "/class-list").header("token", adminToken()).param("grade", "27级"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.classes[0].name").value("27新能源1班"));
    }

    @Test
    void renameClassSyncsRosterAndDeleteIsBlockedWhileStudentsRemain() throws Exception {
        long id = createClass("26级", "26化工工艺1班");
        insertRoster("26级", "26化工工艺1班", "改名甲", "13600002222");

        mockMvc.perform(put(BASE + "/class-list/" + id).header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"26化工工艺2班\"}"))
                .andExpect(jsonPath("$.code").value(200));

        // 花名册跟着改，否则班级与学生脱节
        mockMvc.perform(get(BASE + "/list").header("token", adminToken()).param("keyword", "改名甲"))
                .andExpect(jsonPath("$.data.records[0].className").value("26化工工艺2班"));

        // 班里还有人 → 不允许删除
        mockMvc.perform(delete(BASE + "/class-list/" + id).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("该班还有 1 名学生，请先把学生转到其他班级或删除学生"));
    }

    @Test
    void importCsvRegistersClassesAndSkipsDuplicates() throws Exception {
        String csv = "班级\n26化工工艺1班\n26数控技术1班\n26化工工艺1班\n";
        MockMultipartFile file = new MockMultipartFile("file", "classes.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart(BASE + "/class-list/import").file(file).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                // 两行有效 + 一行重复（被跳过）+ 表头被过滤
                .andExpect(jsonPath("$.data.created").value(2))
                .andExpect(jsonPath("$.data.skipped").value(1));

        // 再导一次：全部幂等跳过，不会产生重复班级
        mockMvc.perform(multipart(BASE + "/class-list/import").file(file).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.created").value(0));

        mockMvc.perform(get(BASE + "/class-list").header("token", adminToken()).param("grade", "26级"))
                .andExpect(jsonPath("$.data.classes.length()").value(2));
    }

    @Test
    void templateIsDownloadableWithToken() throws Exception {
        // 用户反馈「点下载模板提示没有登录」：接口本身没问题，前端必须带 token 头请求。
        // 这里锁定「带 token 能拿到附件」，不带 token 由拦截器返回 401。
        mockMvc.perform(get(BASE + "/class-list/template").header("token", adminToken()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Content-Disposition",
                                org.hamcrest.Matchers.containsString("attachment")));
    }
}
