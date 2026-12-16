package fun.wsss.web.v14;

import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.4：教师删除/批量删除、社团批量删除/批量新增、成员批量移除、管理员联系方式、场次签到明细身份。
 */
class V14BatchTest extends AbstractIntegrationTest {

    @Autowired
    private UserService userService;
    @Autowired
    private TeamService teamService;
    @Autowired
    private MemberService memberService;

    /**
     * 建一个独立超管并返回其 token（测试库没有 seed 管理员，newUser 会占用 userId=1，
     * 直接用 adminToken() 会被拦截器判为"库里已不是管理员"而 403）
     */
    private String superToken() {
        User admin = newUser("v14_super_" + System.nanoTime(), "v14超管");
        admin.setIsAdmin(1);
        admin.setIsSuper(1);
        admin.setPermissions("*");
        admin.setUserKind(2);
        // v1.14 P1-06：高危删除前需校验密码，这里给测试超管一个明文密码
        admin.setPassword("init1234");
        userService.updateById(admin);
        return token(admin.getUserId(), 1);
    }

    private Long createTeacher(String username, String name) throws Exception {
        mockMvc.perform(post("/api/teacher")
                        .header("token", superToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"init1234\",\"realName\":\"" + name + "\"}"))
                .andExpect(jsonPath("$.code").value(200));
        User u = userService.lambdaQuery().eq(User::getUsername, username).one();
        return u.getUserId();
    }

    @Test
    void teacherEditAndDelete() throws Exception {
        String st = superToken();
        Long id = createTeacher("t_edit", "原名");
        mockMvc.perform(put("/api/teacher/" + id)
                        .header("token", st)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"realName\":\"新名\",\"phone\":\"13900000000\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("已保存"));
        org.junit.jupiter.api.Assertions.assertEquals("新名", userService.getById(id).getNickname());

        mockMvc.perform(delete("/api/teacher/" + id).header("token", st))
                .andExpect(jsonPath("$.code").value(200));
        // 逻辑删除后列表不再出现
        mockMvc.perform(get("/api/teacher/list").header("token", st))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[?(@.userId==" + id + ")]").isEmpty());
    }

    @Test
    void teacherBatchDelete() throws Exception {
        String st = superToken();
        Long a = createTeacher("t_ba", "张甲");
        Long b = createTeacher("t_bb", "张乙");
        mockMvc.perform(post("/api/teacher/batch-delete")
                        .header("token", st)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + a + "," + b + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.deleted").value(2));
        org.junit.jupiter.api.Assertions.assertEquals(0, userService.getById(a).getStatus());
    }

    @Test
    void teamBatchCreateAndDelete() throws Exception {
        String st = superToken();
        mockMvc.perform(post("/api/team/batch-create")
                        .header("token", st)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"names\":[\"批量社A\",\"批量社B\",\"批量社A\"]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.created").value(2))
                .andExpect(jsonPath("$.data.skipped").value(1));
        Team ta = teamService.lambdaQuery().eq(Team::getName, "批量社A").one();
        org.junit.jupiter.api.Assertions.assertNotNull(ta);

        // v1.14 P1-06：批量删除需先对当前超管账号做密码二次确认
        mockMvc.perform(post("/api/user/verify-password")
                        .header("token", st)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"init1234\"}"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(post("/api/team/batch-delete")
                        .header("token", st)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + ta.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.deleted").value(1));
    }

    @Test
    void memberBatchRemoveSkipsPresident() throws Exception {
        String st = superToken();
        Team team = newTeam("批量移除社");
        User president = newUser("pres_x", "社长");
        User m1 = newUser("mem_x1", "成员1");
        User m2 = newUser("mem_x2", "成员2");
        Member pm = newMember(team.getId(), president.getUserId(), 2);
        Member mm1 = newMember(team.getId(), m1.getUserId(), 0);
        Member mm2 = newMember(team.getId(), m2.getUserId(), 0);

        mockMvc.perform(post("/api/club/" + team.getId() + "/members/batch-remove")
                        .header("token", st)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + pm.getId() + "," + mm1.getId() + "," + mm2.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.removed").value(2))
                .andExpect(jsonPath("$.data.skipped").value(1));
        // 社长仍在
        org.junit.jupiter.api.Assertions.assertEquals(1, memberService.getById(pm.getId()).getStatus());
    }

    @Test
    void adminContactIsReadable() throws Exception {
        mockMvc.perform(get("/api/config/admin-contact").header("token", superToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.name").exists());
    }

    @Test
    void adminCanSetRoleToPresident() throws Exception {
        String st = superToken();
        Team team = newTeam("设社长社");
        User u = newUser("pres_set", "待设社长");
        Member m = newMember(team.getId(), u.getUserId(), 0);
        mockMvc.perform(put("/api/club/" + team.getId() + "/member/" + m.getId())
                        .header("token", st)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":2}"))
                .andExpect(jsonPath("$.code").value(200));
        org.junit.jupiter.api.Assertions.assertEquals(2, memberService.getById(m.getId()).getRole());
    }
}
