package fun.wsss.web.webui;

import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** WebUI 静态页面与连接地址接口。 */
class WebUiAccessTest extends AbstractIntegrationTest {

    @Test
    void rootRedirectsToWebUi() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/index.html"));
    }

    @Test
    void indexHtmlServesWebUi() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WebUI")))
                .andExpect(content().string(containsString("app.js")));
    }

    @Test
    void webUiAliasRedirectsToIndex() throws Exception {
        mockMvc.perform(get("/webui"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/index.html"));
    }

    @Test
    void accessInfoIsPublicAndContainsPort() throws Exception {
        mockMvc.perform(get("/api/webui/access-info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.port").exists())
                .andExpect(jsonPath("$.data.bindAddress").exists())
                .andExpect(jsonPath("$.data.localUrl").exists())
                .andExpect(jsonPath("$.data.clientEndpoints").isArray())
                .andExpect(jsonPath("$.data.enabled").value(true));
    }
}
