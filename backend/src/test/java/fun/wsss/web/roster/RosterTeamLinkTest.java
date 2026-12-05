package fun.wsss.web.roster;

import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 后台「学生所属社团」接口：查询、加入、改角色、移出、按社团筛花名册。
 */
class RosterTeamLinkTest extends AbstractIntegrationTest {

    @Autowired
    private StudentRosterMapper rosterMapper;

    private StudentRoster newRoster(String className, String realName) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2025-2026-1");
        roster.setClassName(className);
        roster.setRealName(realName);
        roster.setIdCardHash("pending");
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    @Test
    @DisplayName("加入社团 → 查询 → 改角色 → 按社团筛花名册 → 移出")
    void fullMembershipFlow() throws Exception {
        StudentRoster roster = newRoster("25计算机1班", "社团归属测试生");
        Team team = newTeam("归属测试社");

        String body = "{\"teamId\":" + team.getId() + ",\"role\":\"2\"}";
        mockMvc.perform(post("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].teamId").value(team.getId()))
                .andExpect(jsonPath("$.data[0].teamName").value("归属测试社"))
                .andExpect(jsonPath("$.data[0].role").value(2))
                .andExpect(jsonPath("$.data[0].status").value(1));

        // 按社团筛花名册：应能查到这名学生，并带出所属社团展示串
        mockMvc.perform(get("/api/roster/list")
                        .param("teamId", String.valueOf(team.getId()))
                        .header("token", token(880001L, 1)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].teamNames").value("归属测试社(社长)"));
    }

    @Test
    @DisplayName("改角色与移出：移出是逻辑删除，记录仍在但 status=0")
    void changeRoleAndRemove() throws Exception {
        StudentRoster roster = newRoster("25计算机2班", "角色测试生");
        Team team = newTeam("角色测试社");

        mockMvc.perform(post("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + team.getId() + ",\"role\":\"0\"}"))
                .andExpect(jsonPath("$.code").value(200));

        String listJson = mockMvc.perform(get("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1)))
                .andReturn().getResponse().getContentAsString();
        long memberId = com.jayway.jsonpath.JsonPath.parse(listJson).read("$.data[0].memberId", Long.class);

        // v1.11：花名册是学生名单，学生不能被设成「指导教师」（role=3），必须被拒绝
        mockMvc.perform(put("/api/roster/" + roster.getId() + "/teams/" + memberId)
                        .header("token", token(880001L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"3\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(
                        "学生不能被设为指导教师；指导教师请在「教师管理」里绑定社团"));

        // 学生只能升为社长
        mockMvc.perform(put("/api/roster/" + roster.getId() + "/teams/" + memberId)
                        .header("token", token(880001L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"2\"}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1)))
                .andExpect(jsonPath("$.data[0].role").value(2));

        mockMvc.perform(delete("/api/roster/" + roster.getId() + "/teams/" + memberId)
                        .header("token", token(880001L, 1)))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1)))
                .andExpect(jsonPath("$.data[0].status").value(0));
    }

    @Test
    @DisplayName("把学生加入社团时也不能指定为指导教师")
    void studentCannotBeTeacherOnAdd() throws Exception {
        StudentRoster roster = newRoster("25计算机5班", "加社团角色测试生");
        Team team = newTeam("角色拒绝测试社");

        mockMvc.perform(post("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + team.getId() + ",\"role\":\"3\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(
                        "学生不能被设为指导教师；指导教师请在「教师管理」里绑定社团"));

        mockMvc.perform(get("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1)))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    @DisplayName("重复加入同一社团会被拒绝")
    void duplicateJoinRejected() throws Exception {
        StudentRoster roster = newRoster("25计算机3班", "重复测试生");
        Team team = newTeam("重复测试社");
        String body = "{\"teamId\":" + team.getId() + ",\"role\":\"0\"}";

        mockMvc.perform(post("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(880001L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(jsonPath("$.msg").value("该学生已在此社团中"));
    }

    @Test
    @DisplayName("非管理员不能操作学生社团")
    void nonAdminForbidden() throws Exception {
        StudentRoster roster = newRoster("25计算机4班", "权限测试生");
        mockMvc.perform(get("/api/roster/" + roster.getId() + "/teams")
                        .header("token", token(999L, 0)))
                .andExpect(jsonPath("$.code").value(403));
    }
}
