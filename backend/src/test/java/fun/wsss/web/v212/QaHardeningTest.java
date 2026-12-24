package fun.wsss.web.v212;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.config.interceptor.RateLimitInterceptor;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.config.service.SysConfigService;
import fun.wsss.web.leave.entity.LeaveRequest;
import fun.wsss.web.leave.mapper.LeaveRequestMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.news.entity.News;
import fun.wsss.web.news.service.NewsService;
import fun.wsss.web.permission.AdminPermissionCache;
import fun.wsss.web.report.service.ReportService;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.RosterImportService;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.webui.service.DataManagementService;
import fun.wsss.web.webui.service.DangerTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v2.1.2 验收整改回归：锁定 S-01 ~ S-15 的关键安全与数据口径。
 */
class QaHardeningTest extends AbstractIntegrationTest {

    @Autowired
    private AttendanceSessionMapper sessionMapper;
    @Autowired
    private AttendanceRecordMapper recordMapper;
    @Autowired
    private LeaveRequestMapper leaveRequestMapper;
    @Autowired
    private StudentRosterMapper rosterMapper;
    @Autowired
    private SysConfigService sysConfigService;
    @Autowired
    private NewsService newsService;
    @Autowired
    private AdminPermissionCache adminPermissionCache;
    @Autowired
    private ReportService reportService;
    @Autowired
    private RosterImportService rosterImportService;
    @Autowired
    private DataManagementService dataManagementService;
    @Autowired
    private DangerTokenService dangerTokenService;

    private int codeSeq = 770000;

    private AttendanceSession session(Team team, int status, long startOffset, long endOffset) {
        AttendanceSession s = new AttendanceSession();
        s.setTeamId(team.getId());
        s.setTitle("验收场次");
        s.setCode(String.valueOf(++codeSeq));
        s.setStatus(status);
        s.setCreatorId(1L);
        long now = System.currentTimeMillis();
        s.setStartTime(new Date(now + startOffset));
        s.setEndTime(new Date(now + endOffset));
        s.setLateMinutes(5);
        s.setCreateTime(new Date());
        sessionMapper.insert(s);
        return s;
    }

    private MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "qa.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void s01CheckinRequiresActiveMembershipAndJoinTime() throws Exception {
        Team team = newTeam("签到校验社");
        AttendanceSession live = session(team, 1, -60_000L, 3_600_000L);

        User outsider = newUser("qa_outside", "局外人");
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(outsider.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + live.getCode() + "\"}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("你还不是该社团成员，无法签到"));

        User lateJoiner = newUser("qa_latejoin", "后入团");
        Member late = newMember(team.getId(), lateJoiner.getUserId(), 0);
        late.setJoinTime(new Date(live.getStartTime().getTime() + 10_000L));
        memberService.updateById(late);
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(lateJoiner.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + live.getCode() + "\"}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("入团时间晚于本场次开始时间，无法签到"));

        User member = newUser("qa_legit", "在册成员");
        newMember(team.getId(), member.getUserId(), 0);
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(member.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + live.getCode() + "\"}"))
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void s02EndedSessionRejectsManualMark() throws Exception {
        Team team = newTeam("结束场次社");
        AttendanceSession ended = session(team, 0, -7200_000L, -3600_000L);
        User member = newUser("qa_ended_member", "已结束成员");
        newMember(team.getId(), member.getUserId(), 0);
        AttendanceRecord record = new AttendanceRecord();
        record.setSessionId(ended.getId());
        record.setUserId(member.getUserId());
        record.setStatus(1);
        record.setMethod("code");
        record.setCheckinTime(new Date());
        recordMapper.insert(record);

        mockMvc.perform(put("/api/attendance/record/" + record.getId() + "/manual")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":2}"))
                .andExpect(jsonPath("$.code").value(410));

        mockMvc.perform(post("/api/attendance/session/" + ended.getId() + "/manual")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + member.getUserId() + ",\"status\":2}"))
                .andExpect(jsonPath("$.code").value(410));
    }

    @Test
    void s03ReplaceImportPreflightKeepsOriginalRoster() throws Exception {
        String semester = "2099-2100-3";
        String valid = "班级,姓名,身份证号,手机号\n"
                + "测试2401,原有学生,360101200001010011,13800000011\n";
        assertThat(rosterImportService.importFile(csv(valid), "replace", semester).success).isEqualTo(1);

        String broken = "班级,姓名,身份证号,手机号\n"
                + "测试2401,新学生,360101200001010022,13800000012\n"
                + "测试2401,坏行,bad-id,13800000013\n";
        mockMvc.perform(multipart("/api/roster/import")
                        .file(csv(broken))
                        .param("mode", "replace")
                        .param("semester", semester)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.success").value(0))
                .andExpect(jsonPath("$.data.failed").value(1));

        long count = rosterMapper.selectCount(new QueryWrapper<fun.wsss.web.roster.entity.StudentRoster>()
                .lambda().eq(fun.wsss.web.roster.entity.StudentRoster::getSemester, semester)
                .eq(fun.wsss.web.roster.entity.StudentRoster::getRealName, "原有学生"));
        assertThat(count).isEqualTo(1);
    }

    @Test
    void s04ReportPreviewAndListAreScopedForManager() throws Exception {
        Team mine = newTeam("报表我的社");
        Team other = newTeam("报表别人社");
        session(mine, 1, -3600_000L, 3600_000L);
        session(other, 1, -3600_000L, 3600_000L);

        User manager = newUser("qa_report_manager", "报表社长");
        newMember(mine.getId(), manager.getUserId(), 2);

        mockMvc.perform(get("/api/report/preview")
                        .param("detail", "true")
                        .param("from", "2000-01-01")
                        .param("to", "2099-12-31")
                        .header("token", token(manager.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.teams.length()").value(1))
                .andExpect(jsonPath("$.data.teams[0].teamId").value(mine.getId()))
                .andExpect(jsonPath("$.data.members[?(@.teamId==" + other.getId() + ")]").doesNotExist());

        Date from = new Date(System.currentTimeMillis() - 86_400_000L);
        Date to = new Date(System.currentTimeMillis() + 86_400_000L);
        reportService.generate(from, to, "custom", mine.getId());
        reportService.generate(from, to, "custom", other.getId());

        mockMvc.perform(get("/api/report/list")
                        .header("token", token(manager.getUserId(), 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[*].teamId",
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(other.getId().intValue()))));
    }

    @Test
    void s05AbsenceWarningBreaksOnApprovedLeave() throws Exception {
        Team team = newTeam("请假预警社");
        User member = newUser("qa_leave_member", "请假同学");
        newMember(team.getId(), member.getUserId(), 0);
        for (int i = 0; i < 3; i++) {
            session(team, 1, -7200_000L * (3 - i), -3600_000L * (3 - i));
        }
        LeaveRequest leave = new LeaveRequest();
        leave.setTeamId(team.getId());
        leave.setUserId(member.getUserId());
        leave.setStatus(1);
        leave.setStartTime(new Date(System.currentTimeMillis() - 21_600_000L));
        leave.setEndTime(new Date(System.currentTimeMillis() + 3_600_000L));
        leaveRequestMapper.insert(leave);

        List<Map<String, Object>> warnings = reportService.absenceWarning(
                team.getId(), new Date(System.currentTimeMillis() - 86_400_000L),
                new Date(System.currentTimeMillis() + 86_400_000L), 2);
        assertThat(warnings).isEmpty();
    }

    @Test
    void s06ProtectedConfigKeysAreRejected() throws Exception {
        mockMvc.perform(put("/api/config")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"web.cors.allowedOrigins\":\"*\","
                                + "\"report.cron\":\"* * * * * *\"}}"))
                .andExpect(jsonPath("$.code").value(400));
        assertThat(sysConfigService.getValue("web.cors.allowedOrigins", "default")).isEqualTo("default");
    }

    @Test
    void s07DirectJoinRespectsApplySwitch() throws Exception {
        sysConfigService.putValues(Map.of("join.apply.enabled", "false"));
        Team team = newTeam("关闭自助入团社");
        User student = newUser("qa_direct_join", "自助入团学生");

        mockMvc.perform(post("/api/member")
                        .header("token", token(student.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + team.getId() + "}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("当前未开放自主加入社团，请提交入团申请或联系社团管理员"));
    }

    @Test
    void s08NewsEditUsesDatabaseOwnership() throws Exception {
        Team team = newTeam("新闻归属社");
        News platform = new News();
        platform.setTitle("平台公告原文");
        platform.setType("2");
        platform.setStatus(1);
        platform.setCreateId(1L);
        platform.setCreateTime(new Date());
        newsService.save(platform);

        User president = newUser("qa_news_president", "伪造社长");
        newMember(team.getId(), president.getUserId(), 2);

        mockMvc.perform(put("/api/news")
                        .header("token", token(president.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":" + platform.getId() + ",\"title\":\"被篡改\","
                                + "\"teamId\":" + team.getId() + "}"))
                .andExpect(jsonPath("$.code").value(403));
        assertThat(newsService.getById(platform.getId()).getTitle()).isEqualTo("平台公告原文");
        assertThat(newsService.getById(platform.getId()).getTeamId()).isNull();
    }

    @Test
    void s09DisabledAdminCannotRefreshOrRetainPermissionSnapshot() throws Exception {
        User disabled = new User();
        disabled.setUsername("qa_disabled_admin");
        disabled.setPassword("123456");
        disabled.setStatus(0);
        disabled.setIsAdmin(1);
        disabled.setUserKind(2);
        disabled.setIsSuper(1);
        disabled.setPermissions("*");
        userService.save(disabled);
        adminPermissionCache.evict(disabled.getUserId());

        String oldToken = jwtUtils.generateToken(disabled.getUserId(), disabled.getUsername(), 1);
        mockMvc.perform(post("/api/user/refresh").header("token", oldToken))
                .andExpect(jsonPath("$.code").value(403));
        assertThat(adminPermissionCache.snapshot(disabled.getUserId())).isNull();
    }

    @Test
    void s11ForgotPasswordRejectsAmbiguousSameNameAccountsAndValidatesPhone() throws Exception {
        String admin = adminToken();
        mockMvc.perform(put("/api/user/profile")
                        .header("token", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"管理员\",\"phone\":\"12345\"}"))
                .andExpect(jsonPath("$.code").value(400));

        User student = newUser("qa_dup_sort", "同名学生");
        student.setSecurityQuestion("问题？");
        student.setSecurityAnswerHash(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                .encode("答案"));
        userService.updateById(student);

        User teacher = new User();
        teacher.setUsername("qa_dup_sort");
        teacher.setNickname("同名教师");
        teacher.setPassword("123456");
        teacher.setStatus(1);
        teacher.setIsAdmin(0);
        teacher.setUserKind(1);
        teacher.setSecurityQuestion("问题？");
        teacher.setSecurityAnswerHash(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                .encode("答案"));
        userService.save(teacher);

        mockMvc.perform(post("/api/user/forgot/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"qa_dup_sort\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.data.ambiguous").value(true))
                .andExpect(jsonPath("$.data.userKinds").isArray());

        mockMvc.perform(post("/api/user/forgot/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"qa_dup_sort\",\"userKind\":1,"
                                + "\"answer\":\"答案\",\"newPassword\":\"newpass123\"}"))
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void s12SpoofedForwardedHeaderIsIgnoredOutsideTrustedProxies() {
        MockHttpServletRequest direct = new MockHttpServletRequest();
        direct.setRemoteAddr("192.168.1.50");
        direct.addHeader("X-Forwarded-For", "1.2.3.4");
        assertThat(RateLimitInterceptor.clientIp(direct, "127.0.0.1,::1")).isEqualTo("192.168.1.50");

        MockHttpServletRequest proxied = new MockHttpServletRequest();
        proxied.setRemoteAddr("127.0.0.1");
        proxied.addHeader("X-Forwarded-For", "1.2.3.4, 10.0.0.2");
        assertThat(RateLimitInterceptor.clientIp(proxied, "127.0.0.1,::1")).isEqualTo("10.0.0.2");
    }

    @Test
    void s13PartialBackupImportIsRejectedBeforeClearing() {
        Team team = newTeam("备份预检社");
        Map<String, Object> payload = Map.of(
                "modules", List.of("teams", "roster"),
                "data", Map.of("teams", List.of()));
        assertThatThrownBy(() -> dataManagementService.importData(payload, List.of("teams", "roster")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("原库未做任何改动");
        assertThat(teamService.getById(team.getId())).isNotNull();
    }

    @Test
    void s14OrphanPurgeRequiresPasswordConfirmation() throws Exception {
        // 清除其它用例可能残留的 120 秒密码确认窗口
        dangerTokenService.clearPasswordVerification(1L);
        mockMvc.perform(post("/api/roster/orphan-purge").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("请先输入管理员密码进行二次确认"));

        confirmAdminPassword();
        mockMvc.perform(post("/api/roster/orphan-purge").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void s15AnonymousAccessInfoHidesVersionAndLanIps() throws Exception {
        mockMvc.perform(get("/api/webui/access-info"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.version").doesNotExist())
                .andExpect(jsonPath("$.data.currentAccessUrl").doesNotExist())
                .andExpect(jsonPath("$.data.lanIps").doesNotExist())
                .andExpect(jsonPath("$.data.bindAddress").exists());
    }
}
