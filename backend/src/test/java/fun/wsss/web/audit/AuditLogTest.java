package fun.wsss.web.audit;

import fun.wsss.config.jwt.JwtUtils;
import fun.wsss.web.audit.entity.AuditLog;
import fun.wsss.web.audit.service.AuditLogService;
import fun.wsss.web.news.service.NewsService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 操作日志：写操作会被记录，读操作不会；只有管理员能查。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuditLogTest {

    private static final long USER = 80L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtils jwtUtils;

    @MockBean
    private AuditLogService auditLogService;

    @MockBean
    private UserService userService;

    @MockBean
    private NewsService newsService;

    private String token() {
        return jwtUtils.generateToken(USER, "audit-user", 0);
    }

    private void mockProfileUpdate() {
        given(auditLogService.save(any(AuditLog.class))).willReturn(true);
        User user = new User();
        user.setUserId(USER);
        user.setPassword("$2a$10$abcdefghijklmnopqrstuv");
        given(userService.getById(USER)).willReturn(user);
        given(userService.updateById(any(User.class))).willReturn(true);
    }

    @Test
    void writeRequestIsRecorded() throws Exception {
        mockProfileUpdate();

        mockMvc.perform(put("/api/user/profile")
                        .header("token", token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"新昵称\",\"sex\":\"0\",\"phone\":\"13800000000\"}"))
                .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogService).save(captor.capture());
        AuditLog log = captor.getValue();
        assertThat(log.getMethod()).isEqualTo("PUT");
        assertThat(log.getPath()).isEqualTo("/api/user/profile");
        assertThat(log.getUserId()).isEqualTo(USER);
        assertThat(log.getUsername()).isEqualTo("audit-user");
        assertThat(log.getDurationMs()).isNotNull();
        assertThat(log.getBizCode()).isEqualTo(200);
        assertThat(log.getAction()).contains("UserController");
    }

    @Test
    void clientInfoAndQueryAreRecordedWithSensitiveValueMasked() throws Exception {
        mockProfileUpdate();

        mockMvc.perform(put("/api/user/profile")
                        .queryParam("password", "super-secret-value")
                        .queryParam("from", "app")
                        .header("token", token())
                        .header("X-Client-Info", "club_app/2.2.0 (android)")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"新昵称\"}"))
                .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogService).save(captor.capture());
        AuditLog log = captor.getValue();
        assertThat(log.getClientInfo()).isEqualTo("club_app/2.2.0 (android)");
        assertThat(log.getQueryString()).contains("password=***");
        assertThat(log.getQueryString()).contains("from=app");
        assertThat(log.getQueryString()).doesNotContain("super-secret-value");
    }

    @Test
    void authRejectedRequestIsRecordedAsFailure() throws Exception {
        mockMvc.perform(put("/api/user/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"x\"}"))
                .andExpect(jsonPath("$.code").value(401));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogService).save(captor.capture());
        AuditLog log = captor.getValue();
        assertThat(log.getMethod()).isEqualTo("PUT");
        assertThat(log.getPath()).isEqualTo("/api/user/profile");
        assertThat(log.getBizCode()).isEqualTo(401);
        assertThat(log.getResultMsg()).contains("未登录");
        assertThat(log.getAction()).isNotBlank();
    }

    @Test
    void failedReadRequestIsRecorded() throws Exception {
        mockMvc.perform(get("/api/audit/list").header("token", token()))
                .andExpect(jsonPath("$.code").value(403));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogService).save(captor.capture());
        AuditLog log = captor.getValue();
        assertThat(log.getMethod()).isEqualTo("GET");
        assertThat(log.getPath()).isEqualTo("/api/audit/list");
        assertThat(log.getBizCode()).isEqualTo(403);
        assertThat(log.getResultMsg()).isNotBlank();
        assertThat(log.getAction()).isEqualTo("AuditController.list");
    }

    @Test
    void readRequestIsNotRecorded() throws Exception {
        given(newsService.page(any(), any())).willReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());
        mockMvc.perform(get("/api/news/list")).andExpect(jsonPath("$.code").value(200));

        verify(auditLogService, org.mockito.Mockito.never()).save(any(AuditLog.class));
    }

    @Test
    void normalUserCanNotReadAuditList() throws Exception {
        mockMvc.perform(get("/api/audit/list").header("token", token()))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void adminCanReadAuditList() throws Exception {
        given(auditLogService.page(any())).willReturn(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>());

        mockMvc.perform(get("/api/audit/list")
                        .header("token", jwtUtils.generateToken(1L, "admin", 1)))
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void adminCanReadServerLogsButNormalUserCanNot() throws Exception {
        mockMvc.perform(get("/api/audit/logs").header("token", token()))
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(get("/api/audit/logs").param("lines", "50")
                        .header("token", jwtUtils.generateToken(1L, "admin", 1)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.exists").isBoolean())
                .andExpect(jsonPath("$.data.lines").isArray());
    }

    @Test
    void adminCanDownloadDiagnosticZip() throws Exception {
        // 非管理员被管理员拦截器拒绝（沿用统一 HTTP 200 + 业务码 403 的返回约定）
        mockMvc.perform(get("/api/audit/diagnostic").header("token", token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        byte[] body = mockMvc.perform(get("/api/audit/diagnostic")
                        .header("token", jwtUtils.generateToken(1L, "admin", 1)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/zip"))
                .andReturn().getResponse().getContentAsByteArray();
        // ZIP 文件头 PK
        assertThat(body.length).isGreaterThan(4);
        assertThat(body[0]).isEqualTo((byte) 'P');
        assertThat(body[1]).isEqualTo((byte) 'K');
    }
}
