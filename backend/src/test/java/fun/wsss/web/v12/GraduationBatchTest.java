package fun.wsss.web.v12;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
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
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.mapper.UserMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.12 回归：批次归档、毕业签到留档、按批次批量恢复、指导教师账号互通。
 */
class GraduationBatchTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/roster/graduate";

    @Autowired
    private StudentRosterMapper rosterMapper;
    @Autowired
    private GraduatedArchiveMapper archiveMapper;
    @Autowired
    private AttendanceRecordMapper recordMapper;
    @Autowired
    private MemberMapper memberMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private StudentAccountService accountService;

    private String admin() {
        // 避开学生账号主键，否则 AdminPermissionCache 会判成学生返回 403
        return token(990041L, 1);
    }

    private StudentRoster student(String name, String no) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2025-2026-1");
        roster.setClassName("24化工工艺1班");
        roster.setRealName(name);
        roster.setStudentNo(no);
        roster.setGender("男");
        roster.setPhone("13700000001");
        roster.setIdCardHash("hash-" + no + "-" + System.nanoTime());
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    private AttendanceRecord record(Long userId, Long sessionId) {
        AttendanceRecord record = new AttendanceRecord();
        record.setUserId(userId);
        record.setSessionId(sessionId);
        record.setStatus(1);
        record.setCheckinTime(new Date());
        record.setCreateTime(new Date());
        recordMapper.insert(record);
        return record;
    }

    @Test
    @DisplayName("毕业归档生成批次号并保留签到记录，可整批恢复")
    void batchArchiveKeepsRecordsAndRestoresByBatch() throws Exception {
        StudentRoster roster = student("批次甲", "B-001");
        User account = accountService.ensureAccount(roster);
        Team team = newTeam("v1.12 批次社");
        newMember(team.getId(), account.getUserId(), 0);
        record(account.getUserId(), 88L);

        MvcResult result = mockMvc.perform(post(BASE + "/batch").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + roster.getId() + "],\"reason\":\"2026届毕业\"}"))
                .andExpect(jsonPath("$.data.archived").value(1))
                .andExpect(jsonPath("$.data.batchId").isNotEmpty())
                .andReturn();
        String batchId = archiveMapper.selectList(null).get(0).getBatchId();
        assertNotNull(batchId, "归档必须带批次号");

        // 花名册与社团关系清掉，但签到记录保留（留档）
        assertNull(rosterMapper.selectById(roster.getId()), "花名册行必须消失");
        assertEquals(0, memberMapper.selectCount(new QueryWrapper<Member>().lambda()
                .eq(Member::getUserId, account.getUserId())));
        assertEquals(1, recordMapper.selectCount(new QueryWrapper<AttendanceRecord>().lambda()
                .eq(AttendanceRecord::getUserId, account.getUserId())), "毕业签到记录必须保留留档");

        // 批次列表可查到该批次，且归档记录带批次号
        List<GraduatedArchive> archived = archiveMapper.selectList(null);
        assertEquals(1, archived.size());
        assertEquals(batchId, archived.get(0).getBatchId());
        mockMvc.perform(get(BASE + "/batches").header("token", admin()))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].batchId").value(batchId))
                .andExpect(jsonPath("$.data[0].count").value(1));

        // 按批次整批恢复：花名册回来、归档记录清掉，签到记录不受影响
        mockMvc.perform(post(BASE + "/batch/" + batchId + "/restore").header("token", admin()))
                .andExpect(jsonPath("$.data.restored").value(1))
                .andExpect(jsonPath("$.data.skipped.length()").value(0));
        assertEquals(1, rosterMapper.selectCount(new QueryWrapper<StudentRoster>().lambda()
                .eq(StudentRoster::getRealName, "批次甲")));
        assertTrue(archiveMapper.selectList(null).isEmpty(), "整批恢复后归档记录应清掉");
        assertEquals(1, recordMapper.selectCount(new QueryWrapper<AttendanceRecord>().lambda()
                .eq(AttendanceRecord::getUserId, account.getUserId())), "恢复不影响历史签到");
    }

    @Test
    @DisplayName("社团编辑手填指导老师：自动创建教师账号并绑定 role=3")
    void teamEditCreatesTeacherAccountAndBinds() throws Exception {
        Team team = newTeam("v1.12 教师互通社");

        mockMvc.perform(put("/api/team").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + team.getId() + ",\"leader\":\"王老师、李老师\"}"))
                .andExpect(jsonPath("$.code").value(200));

        // 两位老师都建了教师账号
        List<User> teachers = userMapper.selectList(new QueryWrapper<User>().lambda()
                .eq(User::getUserKind, UserKindUtils.KIND_TEACHER)
                .in(User::getNickname, List.of("王老师", "李老师")));
        assertEquals(2, teachers.size(), "手填的两位指导老师都应自动建教师账号");

        // 都绑定了本社团 role=3
        for (User teacher : teachers) {
            assertEquals(1, memberMapper.selectCount(new QueryWrapper<Member>().lambda()
                    .eq(Member::getTeamId, team.getId())
                    .eq(Member::getUserId, teacher.getUserId())
                    .eq(Member::getRole, 3)
                    .eq(Member::getStatus, 1)));
        }
        // 列表「指导老师」列实时可见
        mockMvc.perform(get("/api/team/" + team.getId()).header("token", admin()))
                .andExpect(jsonPath("$.data.advisor").value("王老师、李老师"));
    }
}
