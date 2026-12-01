package fun.wsss.web.joinapply;

import fun.wsss.web.joinapply.entity.JoinApply;
import fun.wsss.web.joinapply.mapper.JoinApplyMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.quitapply.entity.QuitApply;
import fun.wsss.web.quitapply.service.QuitApplyService;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.roster.util.RosterUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.3 加入/退出社团申请：提交校验、审批权限、身份证脱敏、成为成员/退出。
 */
class JoinQuitApplyTest extends AbstractIntegrationTest {

    @Autowired
    private JoinApplyMapper joinApplyMapper;
    @Autowired
    private MemberService memberService;
    @Autowired
    private QuitApplyService quitApplyService;

    private Team team() {
        return newTeam("测试社团");
    }

    private User student() {
        return newUser("stu_apply", "申请人");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder submitJoin(
            Long teamId, Long userId, String className, String realName, String phone, String idCard) {
        return post("/api/join-apply")
                .header("token", token(userId, 0))
                .contentType("application/json")
                .content("{\"teamId\":" + teamId + ",\"className\":\"" + className
                        + "\",\"realName\":\"" + realName + "\",\"phone\":\"" + phone
                        + "\",\"idCard\":\"" + idCard + "\"}");
    }

    @Test
    void submitJoinThenApproveBecomesMember() throws Exception {
        Team team = team();
        User student = student();

        // 提交申请
        mockMvc.perform(submitJoin(team.getId(), student.getUserId(),
                        "计算机2401", "王小明", "13811112222", "360101200001010011"))
                .andExpect(jsonPath("$.code").value(200));

        // 管理员看列表：身份证只返回脱敏 mask，不返回明文/哈希
        mockMvc.perform(get("/api/join-apply/list")
                        .param("teamId", String.valueOf(team.getId()))
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].realName").value("王小明"))
                .andExpect(jsonPath("$.data[0].idCardMask").value("360***********0011"))
                .andExpect(jsonPath("$.data[0].idCardHash").doesNotExist());

        Long applyId = joinApplyMapper.selectJoinApplyList(team.getId(), null, 0).get(0).getId();

        // 通过申请
        mockMvc.perform(put("/api/join-apply/" + applyId + "/approve").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));

        // 成为普通成员 role=0
        java.util.List<Member> members = memberService.list(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Member>()
                .lambda().eq(Member::getTeamId, team.getId()).eq(Member::getUserId, student.getUserId())
                .eq(Member::getStatus, 1));
        org.junit.jupiter.api.Assertions.assertEquals(1, members.size());
        org.junit.jupiter.api.Assertions.assertEquals(0, members.get(0).getRole());
    }

    @Test
    void submitJoinRejectsBadIdCardAndPhone() throws Exception {
        Team team = team();
        User student = student();
        mockMvc.perform(submitJoin(team.getId(), student.getUserId(),
                        "计算机2401", "张三", "123", "360101200001010011"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("联系方式格式不正确"));
    }

    @Test
    void submitJoinRejectsDuplicatePending() throws Exception {
        Team team = team();
        User student = student();
        mockMvc.perform(submitJoin(team.getId(), student.getUserId(),
                        "计算机2401", "张三", "13811112222", "360101200001010011"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(submitJoin(team.getId(), student.getUserId(),
                        "计算机2401", "张三", "13811112222", "360101200001010011"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("你已提交过该社团的申请，请等待审核"));
    }

    @Test
    void nonManagerCannotReview() throws Exception {
        Team team = team();
        User student = student();
        mockMvc.perform(submitJoin(team.getId(), student.getUserId(),
                        "计算机2401", "张三", "13811112222", "360101200001010011"))
                .andExpect(jsonPath("$.code").value(200));
        Long applyId = joinApplyMapper.selectJoinApplyList(team.getId(), null, 0).get(0).getId();

        // 另一个普通学生不能审批
        User other = newUser("stu_other", "路人");
        mockMvc.perform(put("/api/join-apply/" + applyId + "/approve").header("token", token(other.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void quitApplyApproveRemovesMember() throws Exception {
        Team team = team();
        User student = student();
        // 先成为成员
        Member member = newMember(team.getId(), student.getUserId(), 0);

        // 提交退出申请
        mockMvc.perform(post("/api/quit-apply")
                        .header("token", token(student.getUserId(), 0))
                        .contentType("application/json")
                        .content("{\"teamId\":" + team.getId() + ",\"reason\":\"课程冲突\"}"))
                .andExpect(jsonPath("$.code").value(200));

        QuitApply apply = quitApplyService.list(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<QuitApply>()
                .lambda().eq(QuitApply::getTeamId, team.getId()).eq(QuitApply::getUserId, student.getUserId())).get(0);

        mockMvc.perform(put("/api/quit-apply/" + apply.getId() + "/approve").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));

        // member.status 置 0
        java.util.List<Member> members = memberService.list(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Member>()
                .lambda().eq(Member::getTeamId, team.getId()).eq(Member::getUserId, student.getUserId()));
        org.junit.jupiter.api.Assertions.assertEquals(0, members.get(0).getStatus());
    }

    @Test
    void hashIdCardStable() {
        String h1 = RosterUtils.hashIdCard("360101200001010011");
        String h2 = RosterUtils.hashIdCard("360101200001010011");
        org.junit.jupiter.api.Assertions.assertEquals(h1, h2);
        org.junit.jupiter.api.Assertions.assertEquals(64, h1.length());
    }
}
