package fun.wsss.web.v110;

import fun.wsss.web.member.entity.Member;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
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
 * v1.10 需求 8：社长管理板块。
 *
 * <p>锁定的行为：
 * <ol>
 *   <li>任命后立刻出现在社长列表，一人可担任多个社团的社长；</li>
 *   <li>管理员可以手填社长联系方式，社长本人也能改（写的是同一份 sys_user.phone）；</li>
 *   <li>免职只把角色退回普通成员，不把人踢出社团；</li>
 *   <li>非管理员看不到社长列表，非社长改不了 /me。</li>
 * </ol>
 */
class PresidentManageTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/president";

    @Autowired
    private StudentRosterMapper rosterMapper;

    private StudentRoster insertRoster(String realName, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("26级");
        roster.setClassName("26化工工艺1班");
        roster.setRealName(realName);
        roster.setIdCardHash(RosterUtils.hashIdCard("36010120070707" + phone.substring(phone.length() - 4)));
        roster.setStatus(1);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    /** 权限判定看库里的 is_admin，光有 token 不够 */
    private String platformAdminToken() {
        User admin = newUser("v110_test_admin_" + System.nanoTime(), "测试管理员");
        admin.setIsAdmin(1);
        userService.updateById(admin);
        return token(admin.getUserId(), 1);
    }

    /** 任命社长，返回 member 记录ID（接口只回成功消息，这里回查库拿到 memberId） */
    private long appoint(String token, long rosterId, long teamId, String phone) throws Exception {
        String body = "{\"rosterId\":" + rosterId + ",\"teamId\":" + teamId
                + (phone == null ? "" : ",\"phone\":\"" + phone + "\"") + "}";
        mockMvc.perform(post(BASE).header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("已任命为社长"));
        for (Member member : memberService.list()) {
            if (member.getTeamId() != null && member.getTeamId() == teamId
                    && member.getRole() != null && member.getRole() == 2) {
                return member.getId();
            }
        }
        throw new IllegalStateException("任命后找不到社长成员记录");
    }

    @Test
    void appointWritesPhoneAndShowsInList() throws Exception {
        String admin = platformAdminToken();
        Team guitar = newTeam("社长吉他社");
        Team dance = newTeam("社长舞蹈社");
        StudentRoster roster = insertRoster("社长甲", "13500001111");

        long memberId = appoint(admin, roster.getId(), guitar.getId(), "13500001111");

        mockMvc.perform(get(BASE + "/list").header("token", admin))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].memberId").value(memberId))
                .andExpect(jsonPath("$.data.records[0].name").value("社长甲"))
                .andExpect(jsonPath("$.data.records[0].phone").value("13500001111"))
                .andExpect(jsonPath("$.data.records[0].teamName").value("社长吉他社"));

        // 同一个人可以再担任另一个社团的社长
        appoint(admin, roster.getId(), dance.getId(), null);
        mockMvc.perform(get(BASE + "/list").header("token", admin))
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void adminCanEditPhoneAndPresidentCanEditSelf() throws Exception {
        String admin = platformAdminToken();
        Team team = newTeam("社长改电话社");
        StudentRoster roster = insertRoster("社长乙", "13500002222");
        long memberId = appoint(admin, roster.getId(), team.getId(), null);

        // 管理员手填
        mockMvc.perform(put(BASE + "/" + memberId).header("token", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13500003333\"}"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get(BASE + "/list").header("token", admin))
                .andExpect(jsonPath("$.data.records[0].phone").value("13500003333"));

        // 手机号格式不对要中文提示，不能静默写入脏数据
        mockMvc.perform(put(BASE + "/" + memberId).header("token", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"123\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("手机号格式不正确（应为 11 位、1 开头）"));

        // 社长本人在手机端改自己（写同一份 sys_user.phone）
        Member member = memberService.getById(memberId);
        String selfToken = token(member.getUserId(), 0);
        mockMvc.perform(put(BASE + "/me").header("token", selfToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13500004444\"}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get(BASE + "/mine").header("token", selfToken))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].phone").value("13500004444"))
                .andExpect(jsonPath("$.data[0].teamName").value("社长改电话社"));
    }

    @Test
    void removeKeepsStudentInTeam() throws Exception {
        String admin = platformAdminToken();
        Team team = newTeam("社长免职社");
        StudentRoster roster = insertRoster("社长丙", "13500005555");
        long memberId = appoint(admin, roster.getId(), team.getId(), null);

        mockMvc.perform(delete(BASE + "/" + memberId).header("token", admin))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("已免去社长职务，该学生仍保留社团成员身份"));

        Member after = memberService.getById(memberId);
        org.junit.jupiter.api.Assertions.assertEquals(0, after.getRole().intValue());
        org.junit.jupiter.api.Assertions.assertEquals(1, after.getStatus().intValue());

        mockMvc.perform(get(BASE + "/list").header("token", admin))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void onlyAdminCanListAndOnlyPresidentCanEditSelf() throws Exception {
        Team team = newTeam("社长权限社");
        StudentRoster roster = insertRoster("社长丁", "13500006666");
        long memberId = appoint(platformAdminToken(), roster.getId(), team.getId(), null);

        // 普通学生看不到社长列表
        mockMvc.perform(get(BASE + "/list").header("token", token(999999L, 0)))
                .andExpect(jsonPath("$.code").value(403));

        // 非社长改 /me 被拒
        mockMvc.perform(put(BASE + "/me").header("token", token(888888L, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13500007777\"}"))
                .andExpect(jsonPath("$.code").value(403));

        // 免职后不再能改 /me
        Member member = memberService.getById(memberId);
        memberService.updateById(member);
        mockMvc.perform(delete(BASE + "/" + memberId).header("token", platformAdminToken()))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(put(BASE + "/me").header("token", token(member.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"13500007777\"}"))
                .andExpect(jsonPath("$.code").value(403));
    }
}
