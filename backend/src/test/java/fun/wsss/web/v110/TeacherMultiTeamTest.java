package fun.wsss.web.v110;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.10 需求 6 / 7：教师可以绑定多个社团，联系方式按角色分流。
 *
 * <p>锁定的行为：
 * <ol>
 *   <li>一个教师可以同时绑定多个社团，绑定后回显已绑定的社团（不再跳回列表第一个）；</li>
 *   <li>再次保存为子集时多余绑定被解除；</li>
 *   <li>学生看到的联系方式是本社团的指导教师 / 社长，而不是超级管理员；</li>
 *   <li>教师看到的是平台管理员。</li>
 * </ol>
 */
class TeacherMultiTeamTest extends AbstractIntegrationTest {

    @Autowired
    private StudentRosterMapper rosterMapper;

    private User newTeacher(String username, String nickname, String phone) {
        User user = newUser(username, nickname);
        user.setUserKind(UserKindUtils.KIND_TEACHER);
        user.setPhone(phone);
        userService.updateById(user);
        return user;
    }

    private User newStudentUser(String username, String nickname, String phone) {
        User user = newUser(username, nickname);
        user.setPhone(phone);
        userService.updateById(user);
        return user;
    }

    private StudentRoster insertRoster(String realName, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("26级");
        roster.setClassName("26化工工艺1班");
        roster.setRealName(realName);
        roster.setIdCardHash(RosterUtils.hashIdCard("36010120080808" + phone.substring(phone.length() - 4)));
        roster.setStatus(1);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    private String platformAdminToken(String nickname, String phone) {
        User admin = newUser("v110_contact_admin_" + nickname, nickname);
        admin.setIsAdmin(1);
        admin.setPhone(phone);
        userService.updateById(admin);
        return adminToken();
    }

    @Test
    void teacherBindsMultipleTeamsAndEchoesThemBack() throws Exception {
        User teacher = newTeacher("v110_teacher_1", "多社团教师", "13400001111");
        Team guitar = newTeam("多社团吉他社");
        Team dance = newTeam("多社团舞蹈社");
        String id = String.valueOf(teacher.getUserId());

        mockMvc.perform(put("/api/teacher/" + id + "/bind-teams").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamIds\":[" + guitar.getId() + "," + dance.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.bound").value(2))
                .andExpect(jsonPath("$.data.added").value(2));

        // 回显：两个社团都在，不再只有列表里的第一个
        mockMvc.perform(get("/api/teacher/" + id + "/teams").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[*].teamName",
                        org.hamcrest.Matchers.hasItems("多社团吉他社", "多社团舞蹈社")));

        // 只留一个 → 另一个被解除，回显只有剩下的那个
        mockMvc.perform(put("/api/teacher/" + id + "/bind-teams").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamIds\":[" + dance.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.bound").value(1))
                .andExpect(jsonPath("$.data.removed").value(1));

        mockMvc.perform(get("/api/teacher/" + id + "/teams").header("token", adminToken()))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].teamName").value("多社团舞蹈社"));

        // 不存在的社团要给出中文提示
        mockMvc.perform(put("/api/teacher/" + id + "/bind-teams").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamIds\":[999999]}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("社团不存在：999999"));
    }

    @Test
    void studentSeesTeacherOfOwnClubNotSuperAdmin() throws Exception {
        Team team = newTeam("联系方式社团");
        User teacher = newTeacher("v110_teacher_2", "指导张老师", "13400002222");
        newMember(team.getId(), teacher.getUserId(), 3);
        User student = newStudentUser("v110_student_1", "学生甲", "13400003333");
        newMember(team.getId(), student.getUserId(), 0);

        mockMvc.perform(get("/api/contact/for-me").header("token", token(student.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.type").value("club"))
                .andExpect(jsonPath("$.data.contacts[0].role").value("指导教师"))
                .andExpect(jsonPath("$.data.contacts[0].name").value("指导张老师"))
                .andExpect(jsonPath("$.data.contacts[0].phone").value("13400002222"))
                .andExpect(jsonPath("$.data.contacts[0].teamName").value("联系方式社团"));
    }

    @Test
    void studentFallsBackToPresidentWhenNoTeacherPhone() throws Exception {
        Team team = newTeam("社长兜底社");
        User teacherNoPhone = newTeacher("v110_teacher_3", "无手机老师", null);
        newMember(team.getId(), teacherNoPhone.getUserId(), 3);
        User president = newStudentUser("v110_president_1", "社长甲", "13400004444");
        newMember(team.getId(), president.getUserId(), 2);
        User student = newStudentUser("v110_student_2", "学生乙", "13400005555");
        newMember(team.getId(), student.getUserId(), 0);

        mockMvc.perform(get("/api/contact/for-me").header("token", token(student.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.contacts[0].role").value("社长"))
                .andExpect(jsonPath("$.data.contacts[0].name").value("社长甲"));
    }

    @Test
    void studentWithoutClubGetsFriendlyTip() throws Exception {
        User student = newStudentUser("v110_student_3", "无社团学生", "13400006666");
        mockMvc.perform(get("/api/contact/for-me").header("token", token(student.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.type").value("none"))
                .andExpect(jsonPath("$.data.contacts.length()").value(0))
                .andExpect(jsonPath("$.data.tip").value(
                        org.hamcrest.Matchers.containsString("你还没有加入社团")));
    }

    @Test
    void teacherAndPresidentSeePlatformAdmins() throws Exception {
        platformAdminToken("平台李老师", "13400007777");
        User teacher = newTeacher("v110_teacher_4", "看管理员的教师", "13400008888");

        mockMvc.perform(get("/api/contact/for-me").header("token", token(teacher.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.type").value("admin"))
                .andExpect(jsonPath("$.data.contacts[0].role").value("平台管理员"))
                .andExpect(jsonPath("$.data.contacts[0].phone").value("13400007777"));

        // 管理员列表里能拿到刚才那个填了手机号的管理员
        mockMvc.perform(get("/api/contact/admins").header("token", token(teacher.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[*].phone",
                        org.hamcrest.Matchers.hasItem("13400007777")));
        Assertions.assertNotNull(teacher.getUserId());
    }
}
