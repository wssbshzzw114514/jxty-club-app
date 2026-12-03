package fun.wsss.web.user;

import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.user.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 敏感操作二次确认：POST /api/user/verify-password
 *
 * <p>只校验当前登录人的密码，不签发新 token；删除社团等高风险操作依赖它。
 */
class VerifyPasswordTest extends AbstractIntegrationTest {

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User newUserWithPassword(String username, String rawPassword) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setNickname("校验用户");
        user.setSex("0");
        user.setStatus(1);
        user.setIsAdmin(0);
        user.setUserKind(1);
        userService.save(user);
        return user;
    }

    @Test
    @DisplayName("密码正确：返回 ok=true，且不会签发新 token")
    void correctPasswordPasses() throws Exception {
        User user = newUserWithPassword("verify_ok", "Passw0rd!123");
        mockMvc.perform(post("/api/user/verify-password")
                        .header("token", token(user.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Passw0rd!123\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true))
                .andExpect(jsonPath("$.data.token").doesNotExist());
    }

    @Test
    @DisplayName("密码错误：返回明确文案")
    void wrongPasswordRejected() throws Exception {
        User user = newUserWithPassword("verify_bad", "Passw0rd!123");
        mockMvc.perform(post("/api/user/verify-password")
                        .header("token", token(user.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"wrong-password\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("密码不正确"));
    }

    @Test
    @DisplayName("空密码：直接提示，不进入比对")
    void emptyPasswordRejected() throws Exception {
        User user = newUserWithPassword("verify_empty", "Passw0rd!123");
        mockMvc.perform(post("/api/user/verify-password")
                        .header("token", token(user.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(jsonPath("$.msg").value("请输入管理员密码"));
    }

    @Test
    @DisplayName("未登录：401")
    void anonymousRejected() throws Exception {
        mockMvc.perform(post("/api/user/verify-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"whatever\"}"))
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("普通用户（非管理员）也能校验自己的密码，不被管理端拦截")
    void normalUserAllowed() throws Exception {
        User user = newUserWithPassword("verify_normal", "Passw0rd!123");
        mockMvc.perform(post("/api/user/verify-password")
                        .header("token", token(user.getUserId(), 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Passw0rd!123\"}"))
                .andExpect(jsonPath("$.code").value(200));
    }
}
