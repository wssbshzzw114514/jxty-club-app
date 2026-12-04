package fun.wsss.web.v110;

import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.10 需求 1 / 3：考勤管理能一次看多个社团的场次，且加进去的成员一定出现。
 *
 * <p>锁定的行为：
 * <ol>
 *   <li>「全部社团」= 不传 teamIds，一次列出所有场次，并带社团名便于区分；</li>
 *   <li>可以同时选多个社团（teamIds 逗号分隔）；</li>
 *   <li>教师 / 社长只能看到自己管理社团的场次；</li>
 *   <li>批量加成员时单个学生失败不影响其他学生（不再整批回滚却提示成功）。</li>
 * </ol>
 */
class AttendanceSessionsTest extends AbstractIntegrationTest {

    private static final String SESSIONS = "/api/attendance/sessions";

    @Autowired
    private StudentRosterMapper rosterMapper;

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    /** 直接落一个正在签到的场次（走接口需要真实管理员身份与社团管理关系） */
    private Team teamWithSession(String teamName, String title) {
        Team team = newTeam(teamName);
        AttendanceSession session = new AttendanceSession();
        session.setTeamId(team.getId());
        session.setTitle(title);
        session.setCode("11" + team.getId());
        session.setStatus(1);
        session.setStartTime(new Date());
        session.setEndTime(new Date(System.currentTimeMillis() + 3600_000L));
        session.setCreateTime(new Date());
        sessionMapper.insert(session);
        return team;
    }

    private StudentRoster insertRoster(String realName, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("26级");
        roster.setClassName("26化工工艺1班");
        roster.setRealName(realName);
        roster.setIdCardHash(RosterUtils.hashIdCard("36010120090909" + phone.substring(phone.length() - 4)));
        roster.setStatus(1);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    @Test
    void allTeamsListsEveryLiveSessionWithTeamName() throws Exception {
        Team guitar = teamWithSession("场次吉他社", "周三排练");
        teamWithSession("场次舞蹈社", "周四排练");

        // 不传 teamIds = 全部社团
        mockMvc.perform(get(SESSIONS).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records.length()").value(2))
                .andExpect(jsonPath("$.data.records[*].teamName",
                        org.hamcrest.Matchers.hasItems("场次吉他社", "场次舞蹈社")))
                // 正在签到的场次直接列出，不需要先选社团
                .andExpect(jsonPath("$.data.records[?(@.teamId==" + guitar.getId() + ")].status",
                        org.hamcrest.Matchers.hasItem(1)))
                .andExpect(jsonPath("$.data.records[0].signed").value(0))
                .andExpect(jsonPath("$.data.serverTime").exists());
    }

    @Test
    void multiTeamFilterReturnsOnlySelectedTeams() throws Exception {
        Team guitar = teamWithSession("多选吉他社", "排练");
        Team dance = teamWithSession("多选舞蹈社", "排练");
        teamWithSession("多选合唱社", "排练");

        mockMvc.perform(get(SESSIONS).header("token", adminToken())
                        .param("teamIds", guitar.getId() + "," + dance.getId()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records.length()").value(2))
                .andExpect(jsonPath("$.data.records[*].teamName",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("多选合唱社"))));
    }

    @Test
    void teacherOnlySeesOwnManagedTeams() throws Exception {
        Team mine = teamWithSession("教师我的社", "排练");
        teamWithSession("教师别人社", "排练");

        User teacher = newUser("v110_att_teacher", "考勤张老师");
        newMember(mine.getId(), teacher.getUserId(), 3);

        mockMvc.perform(get(SESSIONS).header("token", token(teacher.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].teamName").value("教师我的社"));
    }

    @Test
    void teacherCannotPeekOtherTeamByPassingTeamIds() throws Exception {
        teamWithSession("偷看我的社", "排练");
        Team other = teamWithSession("偷看别人社", "排练");

        User teacher = newUser("v110_att_teacher2", "考勤李老师");
        newMember(other.getId(), teacher.getUserId(), 3);

        // 传了别人的社团ID也只会返回自己管理的社团，越权查询被静默过滤
        mockMvc.perform(get(SESSIONS).header("token", token(teacher.getUserId(), 0))
                        .param("teamIds", String.valueOf(other.getId())))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].teamName").value("偷看别人社"));
    }

    @Test
    void batchAddToleratesSingleFailureAndReportsTotals() throws Exception {
        Team team = newTeam("批量容错社");
        StudentRoster ok1 = insertRoster("容错甲", "13300001111");
        StudentRoster ok2 = insertRoster("容错乙", "13300002222");

        // 中间插一个不存在的花名册ID：其余两个必须照常加入
        mockMvc.perform(post("/api/team/" + team.getId() + "/members/batch-add")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rosterIds\":[" + ok1.getId() + ",99999999," + ok2.getId() + "],\"role\":0}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.added").value(2))
                .andExpect(jsonPath("$.data.totalMembers").value(2));

        // 加完立刻能在成员管理看到，且班级信息正确（H2 下 CAST 截断的回归点）
        mockMvc.perform(get("/api/team/" + team.getId() + "/member-rows").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[*].className",
                        org.hamcrest.Matchers.hasItem("26化工工艺1班")));
    }
}
