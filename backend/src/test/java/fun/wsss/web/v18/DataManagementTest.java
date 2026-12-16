package fun.wsss.web.v18;

import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.webui.controller.WebUiDataController;
import fun.wsss.web.webui.service.DangerTokenService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.8 数据管理：导出 / 导入 / 重置（多层确认）
 *
 * <p>重置是不可逆的高危操作，接口设计上强制三步：
 * 校验密码 → 签发一次性令牌 → 带令牌执行。少了任何一步都会被拒绝。
 */
class DataManagementTest extends AbstractIntegrationTest {

    @Autowired
    private DangerTokenService dangerTokenService;

    /** v1.14 P1-03：危险令牌必须先通过密码确认拿到一次性 proof */
    private String passwordProof() throws Exception {
        String response = mockMvc.perform(post("/api/user/verify-password")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"123456\"}"))
                .andExpect(jsonPath("$.data.proof").isString())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(response, "$.data.proof");
    }

    @Test
    void resetRequiresDangerToken() throws Exception {
        mockMvc.perform(post("/api/webui/data-reset")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value(org.hamcrest.Matchers.containsString("确认令牌无效")));
    }

    @Test
    void resetRejectsInvalidToken() throws Exception {
        mockMvc.perform(post("/api/webui/data-reset")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"totally-wrong-token\"}"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void dangerTokenRequiresConfirmPhrase() throws Exception {
        // 口令不对：签不出来
        mockMvc.perform(post("/api/webui/danger-token")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"reset-data\",\"phrase\":\"随便写\",\"proof\":\"" + passwordProof() + "\"}"))
                .andExpect(jsonPath("$.code").value(400));

        // 动作名不合法
        mockMvc.perform(post("/api/webui/danger-token")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"drop-database\",\"phrase\":\"" + WebUiDataController.CONFIRM_PHRASE + "\",\"proof\":\"" + passwordProof() + "\"}"))
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void resetSucceedsWithValidToken() throws Exception {
        Team team = newTeam("待重置社");
        User user = newUser("reset_u1", "重置成员");

        // 签发令牌
        String response = mockMvc.perform(post("/api/webui/danger-token")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"reset-data\",\"phrase\":\"" + WebUiDataController.CONFIRM_PHRASE + "\",\"proof\":\"" + passwordProof() + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").isString())
                .andReturn().getResponse().getContentAsString();
        String token = com.jayway.jsonpath.JsonPath.read(response, "$.data.token");

        // 执行重置
        mockMvc.perform(post("/api/webui/data-reset")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(jsonPath("$.code").value(200));

        // 令牌一次性：用完即废
        mockMvc.perform(post("/api/webui/data-reset")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\"}"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void dangerTokenCanNotBeReusedAcrossActions() throws Exception {
        String response = mockMvc.perform(post("/api/webui/danger-token")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"reset-data\",\"phrase\":\"" + WebUiDataController.CONFIRM_PHRASE + "\",\"proof\":\"" + passwordProof() + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString();
        String token = com.jayway.jsonpath.JsonPath.read(response, "$.data.token");

        // 拿重置的令牌去做导入：动作不匹配
        mockMvc.perform(post("/api/webui/data-import")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token + "\",\"data\":{}}"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void exportReturnsBusinessData() throws Exception {
        newTeam("导出测试社");
        // v1.9 起导出按模块分包：{version, exportedAt, modules, counts, data:{teams, members, roster, ...}}
        mockMvc.perform(get("/api/webui/data-export").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.modules").isArray())
                .andExpect(jsonPath("$.data.data.teams").isArray())
                .andExpect(jsonPath("$.data.data.members").isArray())
                .andExpect(jsonPath("$.data.data.roster").isArray())
                .andExpect(jsonPath("$.data.counts.teams").isNumber());
    }

    @Test
    void exportRequiresAdmin() throws Exception {
        mockMvc.perform(get("/api/webui/data-export").header("token", token(7777L, 0)))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void overviewShowsWhatWillBeCleared() throws Exception {
        newTeam("统计社");
        // v1.9 起总览会单独列出超管名单：页面上明确告诉管理员"这些一定保留"
        mockMvc.perform(get("/api/webui/data-overview").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.teams").isNumber())
                .andExpect(jsonPath("$.data.accounts").isNumber())
                .andExpect(jsonPath("$.data.superAdmins").isArray());
    }

    @Test
    void normalAdminCanNotResetOrImport() throws Exception {
        // 普通管理员（不是超管）不能执行不可逆的数据操作
        mockMvc.perform(post("/api/webui/data-reset")
                        .header("token", token(6666L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(post("/api/webui/data-import")
                        .header("token", token(6666L, 1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data\":{}}"))
                .andExpect(jsonPath("$.code").value(403));
    }
}
