package fun.wsss.web.audit;

import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 操作日志增强（v2.1）真实库验证：失败请求落库字段完整，列表按结果筛选生效。
 */
class AuditQueryIntegrationTest extends AbstractIntegrationTest {

    @Test
    void failedRequestIsPersistedAndFilteredByResult() throws Exception {
        // 未登录修改资料 → 401，被审计拦截器记为失败
        mockMvc.perform(put("/api/user/profile")
                        .header("X-Client-Info", "club_app/2.2.0 (android)")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"x\"}"))
                .andExpect(jsonPath("$.code").value(401));

        MvcResult result = mockMvc.perform(get("/api/audit/list")
                        .param("result", "fail")
                        .param("keyword", "/api/user/profile")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(body).contains("/api/user/profile");
        assertThat(body).contains("\"bizCode\":401");
        assertThat(body).contains("\"clientInfo\":\"club_app/2.2.0 (android)\"");
        assertThat(body).contains("\"action\":\"UserController.updateProfile\"");
    }
}
