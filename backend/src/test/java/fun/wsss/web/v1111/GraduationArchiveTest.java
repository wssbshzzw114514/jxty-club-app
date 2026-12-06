package fun.wsss.web.v1111;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.roster.entity.GraduatedArchive;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.GraduatedArchiveMapper;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.StudentAccountService;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.mapper.UserMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.11.1 回归：社团社长/指导老师展示、毕业归档、名单预览与恢复。
 */
class GraduationArchiveTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/roster/graduate";

    @Autowired
    private StudentRosterMapper rosterMapper;
    @Autowired
    private GraduatedArchiveMapper archiveMapper;
    @Autowired
    private MemberMapper memberMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private StudentAccountService accountService;

    private String admin() {
        // 避开学生账号主键，否则 AdminPermissionCache 会判成学生返回 403
        return token(990031L, 1);
    }

    private StudentRoster student(String name, String no) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2025-2026-1");
        roster.setClassName("23化工工艺2班");
        roster.setRealName(name);
        roster.setStudentNo(no);
        roster.setGender("女");
        roster.setPhone("13900000001");
        roster.setIdCardHash("hash-" + no + "-" + System.nanoTime());
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    @Test
    @DisplayName("社团列表/详情的学生社长、指导老师来自成员角色，不再是手填负责人")
    void teamLeaderComesFromMemberRoles() throws Exception {
        Team team = newTeam("v1.11.1 展示社");
        team.setLeader("旧负责人");
        teamService.updateById(team);
        User president = newUser("v1111_president", "学生社长甲");
        User advisor = newUser("v1111_advisor", "指导老师乙");
        newMember(team.getId(), president.getUserId(), 2);
        newMember(team.getId(), advisor.getUserId(), 3);

        mockMvc.perform(get("/api/team/list").param("keyword", "展示社")
                        .header("token", admin()))
                .andExpect(jsonPath("$.data.records[0].studentLeader").value("学生社长甲"))
                .andExpect(jsonPath("$.data.records[0].advisor").value("指导老师乙"));
        mockMvc.perform(get("/api/team/" + team.getId()).header("token", admin()))
                .andExpect(jsonPath("$.data.studentLeader").value("学生社长甲"))
                .andExpect(jsonPath("$.data.advisor").value("指导老师乙"));
    }

    @Test
    @DisplayName("毕业批量清除：先真实归档，再从花名册/社团/账号中清掉")
    void batchArchiveRemovesRosterAndMembershipsButKeepsArchive() throws Exception {
        StudentRoster roster = student("毕业甲", "G-001");
        User account = accountService.ensureAccount(roster);
        Team team = newTeam("v1.11.1 毕业社");
        newMember(team.getId(), account.getUserId(), 2);

        mockMvc.perform(post(BASE + "/batch").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + roster.getId() + "],\"reason\":\"2026届毕业\"}"))
                .andExpect(jsonPath("$.data.archived").value(1));

        assertNull(rosterMapper.selectById(roster.getId()), "花名册行必须消失");
        assertEquals(0, memberMapper.selectCount(new QueryWrapper<Member>().lambda()
                .eq(Member::getUserId, account.getUserId())));
        assertNull(userMapper.selectById(account.getUserId()), "学生账号必须清掉，避免孤儿账号");

        List<GraduatedArchive> archived = archiveMapper.selectList(null);
        assertEquals(1, archived.size());
        assertEquals("毕业甲", archived.get(0).getRealName());
        assertEquals(String.valueOf(team.getId()), archived.get(0).getTeamIds());
        assertEquals("2026届毕业", archived.get(0).getReason());
        assertNotNull(archived.get(0).getArchivedAt());
    }

    @Test
    @DisplayName("归档页可查询、恢复；恢复后回到花名册并重建社团身份")
    void archiveListAndRestore() throws Exception {
        StudentRoster roster = student("毕业乙", "G-002");
        User account = accountService.ensureAccount(roster);
        Team team = newTeam("v1.11.1 恢复社");
        newMember(team.getId(), account.getUserId(), 0);

        mockMvc.perform(post(BASE + "/batch").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + roster.getId() + "]}"))
                .andExpect(jsonPath("$.data.archived").value(1));

        mockMvc.perform(get(BASE + "/list").param("keyword", "毕业乙").header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].teamNames").value("v1.11.1 恢复社"));

        Long archiveId = archiveMapper.selectList(null).get(0).getId();
        mockMvc.perform(post(BASE + "/" + archiveId + "/restore").header("token", admin()))
                .andExpect(jsonPath("$.data.realName").value("毕业乙"))
                .andExpect(jsonPath("$.data.restoredMembers").value(1));

        assertEquals(1, rosterMapper.selectCount(new QueryWrapper<StudentRoster>().lambda()
                .eq(StudentRoster::getRealName, "毕业乙")));
        assertNull(archiveMapper.selectById(archiveId), "恢复后归档记录应移除，避免重复归档");
    }

    @Test
    @DisplayName("毕业名单预览：按学号/班级+姓名匹配在册学生，不写库")
    void previewMatchesRosterByName() throws Exception {
        StudentRoster roster = student("毕业丙", "G-003");
        String csv = "班级,姓名,学号\r\n23化工工艺2班,毕业丙,G-003\r\n";
        MockMultipartFile file = new MockMultipartFile("file", "graduates.csv",
                "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart(BASE + "/preview").file(file).header("token", admin()))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.matched").value(1));
        assertNotNull(rosterMapper.selectById(roster.getId()), "预览绝不能写库");
    }
}
