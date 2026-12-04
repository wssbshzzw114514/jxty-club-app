package fun.wsss.web.v18;

import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.8 批量添加成员（需求 4）+ 班级筛选
 *
 * <p>管理员在社团管理里按班级勾选学生，一次性批量加入社团；
 * 已在社团里的学生会被跳过并在 skippedDetail 里说明原因。
 */
class BatchAddMemberTest extends AbstractIntegrationTest {

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private StudentRosterMapper rosterMapper;

    private StudentRoster insertRoster(String className, String realName, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2099-2100-1");
        roster.setClassName(className);
        roster.setRealName(realName);
        roster.setIdCardHash(RosterUtils.hashIdCard("36010120050101" + phone.substring(phone.length() - 4)));
        roster.setStatus(1);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    @Test
    void batchAddMultipleRosterStudentsToTeam() throws Exception {
        Team team = newTeam("批量加入社");
        StudentRoster a = insertRoster("计算机2401", "批量甲", "13900002222");
        StudentRoster b = insertRoster("计算机2401", "批量乙", "13900003333");
        StudentRoster c = insertRoster("计算机2402", "批量丙", "13900004444");

        mockMvc.perform(post("/api/team/" + team.getId() + "/members/batch-add")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterIds\":[" + a.getId() + "," + b.getId() + "," + c.getId() + "],\"role\":0}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.added").value(3))
                .andExpect(jsonPath("$.data.skipped").value(0));

        Assertions.assertEquals(3, memberMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Member>()
                        .lambda().eq(Member::getTeamId, team.getId())));
    }

    @Test
    void batchAddSkipsExistingMembers() throws Exception {
        Team team = newTeam("重复加入社");
        StudentRoster a = insertRoster("计算机2401", "重复甲", "13900005555");

        // 先单独加一次
        mockMvc.perform(post("/api/team/" + team.getId() + "/member")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterId\":" + a.getId() + ",\"role\":0}"))
                .andExpect(jsonPath("$.code").value(200));

        // 再批量加：应被跳过
        mockMvc.perform(post("/api/team/" + team.getId() + "/members/batch-add")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterIds\":[" + a.getId() + "],\"role\":0}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.added").value(0))
                .andExpect(jsonPath("$.data.skipped").value(1))
                .andExpect(jsonPath("$.data.skippedDetail[0].reason").value("重复甲 已在社团中"));
    }

    @Test
    void batchAddRequiresAdmin() throws Exception {
        Team team = newTeam("无权加入社");
        StudentRoster a = insertRoster("计算机2401", "无权甲", "13900006666");

        mockMvc.perform(post("/api/team/" + team.getId() + "/members/batch-add")
                        .header("token", token(8888L, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterIds\":[" + a.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void batchAddWithEmptyListIsRejected() throws Exception {
        Team team = newTeam("空列表社");
        mockMvc.perform(post("/api/team/" + team.getId() + "/members/batch-add")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterIds\":[]}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("请选择要加入的学生"));
    }

    @Test
    void rosterListFiltersByClassName() throws Exception {
        insertRoster("计算机2501", "筛选甲", "13900007777");
        insertRoster("计算机2502", "筛选乙", "13900008888");

        mockMvc.perform(get("/api/roster/list")
                        .header("token", adminToken())
                        .param("className", "计算机2501"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].className").value("计算机2501"))
                .andExpect(jsonPath("$.data.records[0].realName").value("筛选甲"));
    }

    @Test
    void rosterKeywordMatchesNameOrClassOrPhone() throws Exception {
        insertRoster("数控2601", "关键字甲", "13900009999");
        insertRoster("数控2602", "关键字乙", "13800008888");

        // 按姓名命中
        mockMvc.perform(get("/api/roster/list")
                        .header("token", adminToken())
                        .param("keyword", "关键字甲"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].realName").value("关键字甲"));

        // 按班级命中（v1.8 修复：原来姓名+班级 AND 导致搜不到人）
        mockMvc.perform(get("/api/roster/list")
                        .header("token", adminToken())
                        .param("keyword", "数控2602"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].realName").value("关键字乙"));

        // 按手机号命中
        mockMvc.perform(get("/api/roster/list")
                        .header("token", adminToken())
                        .param("keyword", "13900009999"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records.length()").value(1));
    }
}
