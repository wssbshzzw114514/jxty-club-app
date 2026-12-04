package fun.wsss.web.v19;

import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.9 需求 3：成员加入社团后，三个入口必须同时可见。
 *
 * <p>复现用户反馈的「成员加入了社团不显示」：加人成功后
 * <ol>
 *   <li>社团详情 → 成员管理（/api/team/{id}/member-rows）</li>
 *   <li>考勤场次 → 应到名单（/api/attendance/session/{id}）</li>
 *   <li>花名册 → 所属社团（/api/roster/list 的 teamNames 字段）</li>
 * </ol>
 * 三处读的都是 member 表，任何一处为空都说明口径不一致。
 */
class MemberVisibilityTest extends AbstractIntegrationTest {

    @Autowired
    private StudentRosterMapper rosterMapper;

    private StudentRoster insertRoster(String className, String realName, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2099-2100-1");
        roster.setClassName(className);
        roster.setRealName(realName);
        roster.setIdCardHash(RosterUtils.hashIdCard("36010120050505" + phone.substring(phone.length() - 4)));
        roster.setStatus(1);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    @Test
    void memberIsVisibleInTeamDetailAttendanceAndRoster() throws Exception {
        Team team = newTeam("可见性验证社");
        StudentRoster roster = insertRoster("可见性2401", "可见甲", "13700001111");
        String admin = platformAdminToken();

        mockMvc.perform(post("/api/team/" + team.getId() + "/members/batch-add")
                        .header("token", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterIds\":[" + roster.getId() + "],\"role\":0}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.added").value(1));

        // 1) 社团详情成员列表
        mockMvc.perform(get("/api/team/" + team.getId() + "/member-rows")
                        .header("token", admin))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].userName").value("可见甲"));

        // 2) 花名册「所属社团」
        mockMvc.perform(get("/api/roster/list")
                        .header("token", admin)
                        .param("keyword", "可见甲"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].teamNames").value("可见性验证社"));

        // 3) 考勤场次应到名单
        String body = "{\"teamId\":" + team.getId() + ",\"title\":\"可见性场次\",\"minutes\":30}";
        String response = mockMvc.perform(post("/api/attendance/session")
                        .header("token", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString();
        long sessionId = com.jayway.jsonpath.JsonPath.parse(response).read("$.data.id", Long.class);

        mockMvc.perform(get("/api/attendance/session/" + sessionId)
                        .header("token", admin))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.members.length()").value(1))
                .andExpect(jsonPath("$.data.members[0].nickName").value("可见甲"));
    }

    /** 权限判定要看库里的 is_admin，光有 token 不够 */
    private String platformAdminToken() {
        var admin = newUser("v19_test_admin", "测试管理员");
        admin.setIsAdmin(1);
        userService.updateById(admin);
        return token(admin.getUserId(), 1);
    }

    @Test
    void memberCandidatesMarkExistingMembersAndFilterByClass() throws Exception {
        Team team = newTeam("候选人社");
        StudentRoster inTeam = insertRoster("候选2401", "候选甲", "13700002222");
        insertRoster("候选2402", "候选乙", "13700003333");

        mockMvc.perform(post("/api/team/" + team.getId() + "/members/batch-add")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterIds\":[" + inTeam.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/team/" + team.getId() + "/member-candidates")
                        .header("token", adminToken())
                        .param("className", "候选2401"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.rows.length()").value(1))
                .andExpect(jsonPath("$.data.rows[0].realName").value("候选甲"))
                .andExpect(jsonPath("$.data.rows[0].inTeam").value(true));

        mockMvc.perform(get("/api/team/" + team.getId() + "/member-candidates")
                        .header("token", adminToken())
                        .param("className", "候选2402"))
                .andExpect(jsonPath("$.data.rows[0].inTeam").value(false));
    }

    @Test
    void adminClassesReturnsStructuredPayload() throws Exception {
        insertRoster("结构2401", "结构甲", "13700004444");
        mockMvc.perform(get("/api/roster/admin-classes")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.classes").isArray())
                .andExpect(jsonPath("$.data.semesters").isArray());
    }
}
