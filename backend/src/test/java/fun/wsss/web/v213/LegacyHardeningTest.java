package fun.wsss.web.v213;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.joinapply.entity.JoinApply;
import fun.wsss.web.joinapply.mapper.JoinApplyMapper;
import fun.wsss.web.roster.entity.GraduatedArchive;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.GraduatedArchiveMapper;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.GraduationArchiveService;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.webui.controller.WebUiAccessConfigController;
import fun.wsss.web.webui.service.DataManagementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v2.1.3 验收单 §3.4 P0~P1 遗留项回归。
 */
class LegacyHardeningTest extends AbstractIntegrationTest {

    @Autowired
    private DataManagementService dataManagementService;
    @Autowired
    private JoinApplyMapper joinApplyMapper;
    @Autowired
    private StudentRosterMapper rosterMapper;
    @Autowired
    private GraduatedArchiveMapper archiveMapper;
    @Autowired
    private GraduationArchiveService graduationArchiveService;
    @Autowired
    private AttendanceSessionMapper sessionMapper;
    @Autowired
    private AttendanceRecordMapper recordMapper;

    @Test
    @SuppressWarnings("unchecked")
    void p02BackupExportStripsPasswordHashes() {
        String passwordHash = userService.getById(1L) == null ? null : userService.getById(1L).getPassword();
        adminToken();
        Map<String, Object> backup = dataManagementService.exportData(List.of("accounts"));
        Map<String, Object> data = (Map<String, Object>) backup.get("data");
        for (String key : List.of("accounts", "superAdmins")) {
            for (User user : (List<User>) data.get(key)) {
                assertThat(user.getPassword()).isNull();
                assertThat(user.getSecurityAnswerHash()).isNull();
            }
        }
        assertThat(passwordHash == null || !backup.toString().contains(passwordHash)).isTrue();
    }

    @Test
    void p03NormalAdminReadRespectsModulePermissions() throws Exception {
        User normal = new User();
        normal.setUsername("p03_normal_admin");
        normal.setPassword("123456");
        normal.setStatus(1);
        normal.setIsAdmin(1);
        normal.setUserKind(2);
        normal.setPermissions("roster");
        userService.save(normal);
        String token = jwtUtils.generateToken(normal.getUserId(), normal.getUsername(), 1);

        mockMvc.perform(get("/api/roster/list").header("token", token))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/api/report/list").header("token", token))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("没有该模块的操作权限"));
    }

    @Test
    void p04ConnectionSelfCheckBlocksInternalTargets() {
        assertThat(WebUiAccessConfigController.publicTargetError("http://127.0.0.1:8888/api/auth/providers")).isNotNull();
        assertThat(WebUiAccessConfigController.publicTargetError("http://localhost:8888/api/auth/providers")).isNotNull();
        assertThat(WebUiAccessConfigController.publicTargetError("http://169.254.169.254/latest/meta-data/")).isNotNull();
        assertThat(WebUiAccessConfigController.publicTargetError("http://192.168.1.10:8888/api/auth/providers")).isNotNull();
        assertThat(WebUiAccessConfigController.publicTargetError("https://club.example.com:8080/api/auth/providers")).isNotNull();
        assertThat(WebUiAccessConfigController.publicHostError("club.example.com")).isNull();
    }

    @Test
    void p01DuplicateApprovalIsRejected() throws Exception {
        var team = newTeam("并发审批社");
        User applicant = newUser("p01_applicant", "申请人");
        JoinApply apply = new JoinApply();
        apply.setTeamId(team.getId());
        apply.setUserId(applicant.getUserId());
        apply.setRealName("并发入团测试");
        apply.setStatus(0);
        apply.setApplyTime(new Date());
        joinApplyMapper.insert(apply);

        String url = "/api/join-apply/" + apply.getId() + "/approve";
        mockMvc.perform(put(url).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(put(url).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("该申请已处理"));
    }

    @Test
    void p02LeaveValidatesRangeOverlapAndDuration() throws Exception {
        var team = newTeam("请假强校验社");
        User member = newUser("p02_leave_member", "请假同学");
        newMember(team.getId(), member.getUserId(), 0);
        String token = token(member.getUserId(), 0);
        String valid = "{\"teamId\":" + team.getId() + ",\"startTime\":\"2026-11-02 08:00:00\","
                + "\"endTime\":\"2026-11-02 12:00:00\",\"reason\":\"看病\"}";

        mockMvc.perform(post("/api/leave/apply").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(jsonPath("$.code").value(200));

        // 重叠的请假被拒
        mockMvc.perform(post("/api/leave/apply").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + team.getId() + ",\"startTime\":\"2026-11-02 10:00:00\","
                                + "\"endTime\":\"2026-11-02 14:00:00\",\"reason\":\"重复\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("该时段已有待审批或已通过的请假，请勿重复申请"));

        // 超过 7 天被拒
        mockMvc.perform(post("/api/leave/apply").header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + team.getId() + ",\"startTime\":\"2026-11-05 08:00:00\","
                                + "\"endTime\":\"2026-11-20 08:00:00\",\"reason\":\"长假\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("单次请假不能超过 7 天，请分次申请"));
    }

    @Test
    void p03GraduationRestoreRelinksAttendanceRecords() {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("24级");
        roster.setClassName("24归档测试班");
        roster.setRealName("归档重连同学");
        roster.setIdCardHash("hash-relink-" + System.nanoTime());
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);

        User oldUser = newUser("stu_" + roster.getId(), "归档重连同学");
        var team = newTeam("归档重连社");
        newMember(team.getId(), oldUser.getUserId(), 0);

        AttendanceSession session = new AttendanceSession();
        session.setTeamId(team.getId());
        session.setTitle("归档历史场次");
        session.setCode("998877");
        session.setStatus(0);
        session.setCreatorId(oldUser.getUserId());
        session.setStartTime(new Date(System.currentTimeMillis() - 7200_000L));
        session.setEndTime(new Date(System.currentTimeMillis() - 3600_000L));
        session.setCreateTime(new Date());
        sessionMapper.insert(session);

        AttendanceRecord record = new AttendanceRecord();
        record.setSessionId(session.getId());
        record.setUserId(oldUser.getUserId());
        record.setStatus(1);
        record.setMethod("code");
        record.setCheckinTime(new Date());
        recordMapper.insert(record);

        Map<String, Object> archived = graduationArchiveService.batchArchive(
                List.of(roster.getId()), "毕业测试", 1L, "admin");
        assertThat(archived.get("archived")).isEqualTo(1);
        GraduatedArchive row = archiveMapper.selectList(new QueryWrapper<GraduatedArchive>()
                .lambda().eq(GraduatedArchive::getRosterId, roster.getId())).get(0);
        assertThat(row.getOldUserId()).isEqualTo(oldUser.getUserId());

        Map<String, Object> restored = graduationArchiveService.restore(row.getId());
        assertThat(restored.get("userId")).isNotNull();
        assertThat(recordMapper.selectById(record.getId()).getUserId())
                .isEqualTo(restored.get("userId"));
    }
}
