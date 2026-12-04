package fun.wsss.web.v18;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.8 学生不能被直接提权为管理员（需求 2）
 *
 * <p>管理员账号必须由超管在「管理员账号」页面手动创建；
 * 花名册里的学生无论从哪个入口建号，都只能是普通学生。
 */
class StudentCannotBeAdminTest extends AbstractIntegrationTest {

    @Autowired
    private StudentRosterMapper rosterMapper;

    @Autowired
    private MemberMapper memberMapper;

    /** 由手机号后四位推导测试用身份证号，保证哈希能对上 */
    private static String idCardOf(String phone) {
        return "36010120050101" + phone.substring(phone.length() - 4);
    }

    private StudentRoster insertRoster(String realName, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2099-2100-1");
        roster.setClassName("计算机2401");
        roster.setRealName(realName);
        roster.setIdCardHash(RosterUtils.hashIdCard(idCardOf(phone)));
        roster.setStatus(1);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    @Test
    void rosterStudentAccountIsNeverAdmin() throws Exception {
        StudentRoster roster = insertRoster("普通学生甲", "13900011001");
        Team team = newTeam("提权测试社");

        mockMvc.perform(post("/api/team/" + team.getId() + "/member")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterId\":" + roster.getId() + ",\"role\":0}"))
                .andExpect(jsonPath("$.code").value(200));

        User user = userService.getOne(new QueryWrapper<User>()
                .lambda().eq(User::getUsername, "stu_" + roster.getId()));
        Assertions.assertNotNull(user);
        Assertions.assertEquals(0, user.getIsAdmin(), "花名册学生的账号不得是管理员");
        Assertions.assertEquals(0, user.getIsSuper(), "花名册学生的账号不得是超管");
        Assertions.assertEquals(UserKindUtils.KIND_STUDENT, user.getUserKind());
        Assertions.assertEquals(roster.getId(), user.getRosterId());
    }

    @Test
    void tamperedAdminFlagIsCorrectedBackToStudent() throws Exception {
        StudentRoster roster = insertRoster("被改过的学生", "13900011002");

        // 模拟历史脏数据：有人把学生账号的 is_admin 改成了 1
        User tampered = new User();
        tampered.setUsername("stu_" + roster.getId());
        tampered.setPassword("$2a$10$abcdefghijklmnopqrstuv");
        tampered.setNickname("被改过的学生");
        tampered.setStatus(1);
        tampered.setIsAdmin(1);
        tampered.setIsSuper(1);
        tampered.setPermissions("*");
        tampered.setUserKind(UserKindUtils.KIND_ADMIN);
        userService.save(tampered);

        // 触发一次建号路径
        Team team = newTeam("纠正测试社");
        mockMvc.perform(post("/api/team/" + team.getId() + "/member")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterId\":" + roster.getId() + ",\"role\":0}"))
                .andExpect(jsonPath("$.code").value(200));

        User fixed = userService.getOne(new QueryWrapper<User>()
                .lambda().eq(User::getUsername, "stu_" + roster.getId()));
        Assertions.assertEquals(0, fixed.getIsAdmin(), "学生账号的管理员标识必须被纠正回 0");
        Assertions.assertEquals(0, fixed.getIsSuper());
        Assertions.assertEquals(UserKindUtils.KIND_STUDENT, fixed.getUserKind());
    }

    @Test
    void bindCanNotPromoteStudentToAdmin() throws Exception {
        StudentRoster roster = insertRoster("绑定学生", "13900011003");

        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"绑定学生\","
                                + "\"idCard\":\"" + idCardOf("13900011003") + "\",\"phone\":\"13900011003\",\"password\":\"bindpass123\"}"))
                .andExpect(jsonPath("$.code").value(200));

        User user = userService.getOne(new QueryWrapper<User>()
                .lambda().eq(User::getUsername, "stu_" + roster.getId()));
        Assertions.assertEquals(0, user.getIsAdmin());
        Assertions.assertEquals(1, user.getBindStatus());
    }
}
