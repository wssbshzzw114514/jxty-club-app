package fun.wsss.web.webui;

import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 连接设置在线读写：公网域名 / 对外 IP / 跨域来源。
 *
 * <p>写入 sys_config 后，地址展示接口应立即反映新值（不用重启）。
 */
class WebUiAccessConfigTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("保存公网域名与 IP 后，access-info 立即生效")
    void saveTakesEffectImmediately() throws Exception {
        mockMvc.perform(put("/api/webui/access-config")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicBaseUrl\":\"https://club.example.com\","
                                + "\"advertiseIps\":[\"192.168.1.10\"],"
                                + "\"corsOrigins\":[\"https://club.example.com\"]}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/webui/access-config")
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.publicBaseUrl").value("https://club.example.com"))
                .andExpect(jsonPath("$.data.publicBaseUrlSource").value("db"))
                .andExpect(jsonPath("$.data.advertiseIps[0]").value("192.168.1.10"))
                .andExpect(jsonPath("$.data.corsOrigins[0]").value("https://club.example.com"));

        // 公开的地址展示接口也要读到库里的配置
        mockMvc.perform(get("/api/webui/access-info"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.publicBaseUrl").value("https://club.example.com"))
                .andExpect(jsonPath("$.data.publicClientEndpoint").value("club.example.com:443"));
    }

    @Test
    @DisplayName("非法公网地址被拒绝")
    void invalidPublicUrlRejected() throws Exception {
        mockMvc.perform(put("/api/webui/access-config")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicBaseUrl\":\"club.example.com\"}"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("非法 IP 被拒绝")
    void invalidIpRejected() throws Exception {
        mockMvc.perform(put("/api/webui/access-config")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"advertiseIps\":[\"192.168.1\"]}"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("非管理员不能读写连接设置")
    void nonAdminForbidden() throws Exception {
        mockMvc.perform(get("/api/webui/access-config")
                        .header("token", token(888L, 0)))
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(put("/api/webui/access-config")
                        .header("token", token(888L, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publicBaseUrl\":\"https://x.example.com\"}"))
                .andExpect(jsonPath("$.code").value(403));
    }
}
