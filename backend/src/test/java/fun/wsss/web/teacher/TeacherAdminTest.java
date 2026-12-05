package fun.wsss.web.teacher;

import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 教师管理：创建（user_kind=1）、列表、绑定/解绑社团（role=3 获社团管理权）。
 */
class TeacherAdminTest extends AbstractIntegrationTest {

    @Test
    void createAndListTeacher() throws Exception {
        mockMvc.perform(post("/api/teacher")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_wang\",\"password\":\"init1234\",\"realName\":\"王老师\",\"phone\":\"13800000000\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("创建成功"));

        // 重复用户名
        mockMvc.perform(post("/api/teacher")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_wang\",\"password\":\"init1234\",\"realName\":\"王老师\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("用户名「t_wang」已有教师账号，请换一个"));

        // 列表只含教师
        mockMvc.perform(get("/api/teacher/list").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].nickname").value("王老师"))
                .andExpect(jsonPath("$.data.records[0].userKind").value(1))
                .andExpect(jsonPath("$.data.records[0].password").doesNotExist());

        // 非管理员不能创建
        mockMvc.perform(post("/api/teacher")
                        .header("token", token(60L, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_li\",\"password\":\"init1234\",\"realName\":\"李老师\"}"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void bindTeamGrantsClubManagerPermission() throws Exception {
        mockMvc.perform(post("/api/teacher")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_zhao\",\"password\":\"init1234\",\"realName\":\"赵老师\"}"))
                .andExpect(jsonPath("$.code").value(200));
        String list = mockMvc.perform(get("/api/teacher/list").header("token", adminToken()))
                .andReturn().getResponse().getContentAsString();
        Long teacherId = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(list).get("data").get("records").get(0).get("userId").asLong();

        Long teamId = newTeam("教师绑定社").getId();

        // 绑定前不能管理社团
        mockMvc.perform(post("/api/attendance/session")
                        .header("token", token(teacherId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + ",\"title\":\"x\",\"minutes\":30}"))
                .andExpect(jsonPath("$.code").value(403));

        // 管理员绑定
        mockMvc.perform(put("/api/teacher/" + teacherId + "/bind-team")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + "}"))
                .andExpect(jsonPath("$.code").value(200));

        // 重复绑定
        mockMvc.perform(put("/api/teacher/" + teacherId + "/bind-team")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + "}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("该教师已在此社团中"));

        // 绑定后指导教师（role=3）获得社团管理权
        mockMvc.perform(post("/api/attendance/session")
                        .header("token", token(teacherId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + ",\"title\":\"教师发起的考勤\",\"minutes\":30}"))
                .andExpect(jsonPath("$.code").value(200));

        // 解绑后权限收回
        mockMvc.perform(put("/api/teacher/" + teacherId + "/unbind-team")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + "}"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(post("/api/attendance/session")
                        .header("token", token(teacherId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + ",\"title\":\"y\",\"minutes\":30}"))
                .andExpect(jsonPath("$.code").value(403));
    }
}
