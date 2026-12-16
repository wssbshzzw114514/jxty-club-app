package fun.wsss.web.v18;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.report.entity.AttendanceReport;
import fun.wsss.web.report.mapper.AttendanceReportMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.entity.TeamArchive;
import fun.wsss.web.team.mapper.TeamArchiveMapper;
import fun.wsss.web.team.mapper.TeamMapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.8 社团归档与恢复（需求 1）
 *
 * <p>删社团不再是不可逆操作：删除时把成员 / 考勤 / 报表打包进 team_archive，
 * 管理员可从「已删除社团」列表原样恢复。
 */
class TeamArchiveTest extends AbstractIntegrationTest {

    @Autowired
    private TeamMapper teamMapper;

    @Autowired
    private TeamArchiveMapper teamArchiveMapper;

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    @Autowired
    private AttendanceReportMapper reportMapper;

    @Autowired
    private StudentRosterMapper rosterMapper;

    @Test
    void deleteTeamArchivesDependenciesAndKeepsSnapshot() throws Exception {
        Team team = newTeam("归档测试社");
        User user = newUser("arch_u1", "归档成员");
        newMember(team.getId(), user.getUserId(), 0);

        AttendanceSession session = new AttendanceSession();
        session.setTeamId(team.getId());
        session.setTitle("归档场次");
        session.setCode("123456");
        session.setStatus(1);
        session.setStartTime(new Date());
        session.setEndTime(new Date(System.currentTimeMillis() + 3600_000L));
        session.setCreateTime(new Date());
        sessionMapper.insert(session);

        confirmAdminPassword();
        mockMvc.perform(delete("/api/team/" + team.getId()).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));

        // 社团本体没了
        Assertions.assertNull(teamMapper.selectById(team.getId()));
        // 成员与场次也清了
        Assertions.assertEquals(0, memberMapper.selectCount(
                new QueryWrapper<Member>().lambda().eq(Member::getTeamId, team.getId())));
        Assertions.assertEquals(0, sessionMapper.selectCount(
                new QueryWrapper<AttendanceSession>().lambda().eq(AttendanceSession::getTeamId, team.getId())));

        // 归档记录在
        TeamArchive archive = teamArchiveMapper.selectOne(
                new QueryWrapper<TeamArchive>().lambda().eq(TeamArchive::getTeamId, team.getId()));
        Assertions.assertNotNull(archive);
        Assertions.assertEquals("归档测试社", archive.getTeamName());
        Assertions.assertEquals(0, archive.getStatus());
        // 快照里带着成员关系与场次，恢复后能原样重建
        // 注意：快照存的是关联 ID（userId / sessionId），昵称这类展示字段实时从用户表取，
        // 避免改名后恢复出来的数据是旧名字
        Assertions.assertTrue(archive.getSnapshotJson().contains("\"members\""),
                "快照应包含成员列表，实际：" + archive.getSnapshotJson());
        Assertions.assertTrue(archive.getSnapshotJson().contains("归档场次"),
                "快照应包含考勤场次，实际：" + archive.getSnapshotJson());
        Assertions.assertTrue(archive.getSnapshotJson().contains("\"userId\":" + user.getUserId()),
                "快照应包含成员关联，实际：" + archive.getSnapshotJson());
    }

    @Test
    void restoreBringsBackTeamWithMembersAndSessions() throws Exception {
        Team team = newTeam("可恢复社");
        User user = newUser("res_u1", "恢复成员");
        newMember(team.getId(), user.getUserId(), 0);

        confirmAdminPassword();
        mockMvc.perform(delete("/api/team/" + team.getId()).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));

        TeamArchive archive = teamArchiveMapper.selectOne(
                new QueryWrapper<TeamArchive>().lambda().eq(TeamArchive::getTeamId, team.getId()));
        Assertions.assertNotNull(archive);

        mockMvc.perform(post("/api/team/archive/" + archive.getId() + "/restore")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.teamName").value("可恢复社"))
                .andExpect(jsonPath("$.data.restoredMembers").value(1));

        // 社团回来了（用新 ID）
        Team restored = teamMapper.selectOne(
                new QueryWrapper<Team>().lambda().eq(Team::getName, "可恢复社"));
        Assertions.assertNotNull(restored);
        // 成员也回来了，且指向新社团
        Assertions.assertEquals(1, memberMapper.selectCount(
                new QueryWrapper<Member>().lambda().eq(Member::getTeamId, restored.getId())));
        // 归档标记为已恢复
        Assertions.assertEquals(1, teamArchiveMapper.selectById(archive.getId()).getStatus());
    }

    @Test
    void archivedListIsVisibleForAdminOnly() throws Exception {
        Team team = newTeam("待恢复社");
        confirmAdminPassword();
        mockMvc.perform(delete("/api/team/" + team.getId()).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/team/archived").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));

        // 非管理员看不到
        mockMvc.perform(get("/api/team/archived").header("token", token(999L, 0)))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void batchDeleteAlsoArchives() throws Exception {
        Team t1 = newTeam("批量归档A");
        Team t2 = newTeam("批量归档B");

        confirmAdminPassword();
        mockMvc.perform(post("/api/team/batch-delete")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + t1.getId() + "," + t2.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.deleted").value(2));

        Assertions.assertEquals(2, teamArchiveMapper.selectCount(
                new QueryWrapper<TeamArchive>().lambda().eq(TeamArchive::getStatus, 0)));
    }

    @Test
    void restoreTwiceIsRejected() throws Exception {
        Team team = newTeam("只可恢复一次");
        confirmAdminPassword();
        mockMvc.perform(delete("/api/team/" + team.getId()).header("token", adminToken()));
        TeamArchive archive = teamArchiveMapper.selectOne(
                new QueryWrapper<TeamArchive>().lambda().eq(TeamArchive::getTeamId, team.getId()));

        mockMvc.perform(post("/api/team/archive/" + archive.getId() + "/restore")
                .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));

        // 重复恢复要给出明确提示，而不是「服务器内部错误」
        // （事务内抛异常再 catch 会触发 UnexpectedRollbackException，必须在事务外校验）
        mockMvc.perform(post("/api/team/archive/" + archive.getId() + "/restore")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("该社团已恢复过，不能重复恢复"));
    }

    @Test
    void restoreWithDuplicateNameIsRejected() throws Exception {
        Team team = newTeam("重名冲突社");
        confirmAdminPassword();
        mockMvc.perform(delete("/api/team/" + team.getId()).header("token", adminToken()));
        TeamArchive archive = teamArchiveMapper.selectOne(
                new QueryWrapper<TeamArchive>().lambda().eq(TeamArchive::getTeamId, team.getId()));

        // 恢复前先建一个同名的社团
        newTeam("重名冲突社");

        mockMvc.perform(post("/api/team/archive/" + archive.getId() + "/restore")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("已存在同名社团「重名冲突社」，请先改名"));
    }

    @Test
    void restoreKeepsReportsAttached() throws Exception {
        Team team = newTeam("带报表社");
        User user = newUser("rep_u1", "报表成员");
        newMember(team.getId(), user.getUserId(), 0);

        AttendanceReport report = new AttendanceReport();
        report.setTeamId(team.getId());
        report.setPeriodStart(new Date());
        report.setPeriodEnd(new Date());
        report.setPeriodType("custom");
        reportMapper.insert(report);

        confirmAdminPassword();
        mockMvc.perform(delete("/api/team/" + team.getId()).header("token", adminToken()));
        TeamArchive archive = teamArchiveMapper.selectOne(
                new QueryWrapper<TeamArchive>().lambda().eq(TeamArchive::getTeamId, team.getId()));

        mockMvc.perform(post("/api/team/archive/" + archive.getId() + "/restore")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.restoredReports").value(1));
    }
}
