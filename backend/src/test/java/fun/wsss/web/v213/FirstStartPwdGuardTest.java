package fun.wsss.web.v213;

import fun.wsss.config.jwt.JwtUtils;
import fun.wsss.config.security.FirstStartSecurityGuard;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** v2.1.3 P0-01：默认弱口令账号首启强制改密。 */
@SpringBootTest(properties = "security.first-start-force-pwd=true")
@AutoConfigureMockMvc
@Transactional
class FirstStartPwdGuardTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private UserService userService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private FirstStartSecurityGuard guard;

    @Test
    void weakAdminMustChangePasswordBeforeBusinessApis() throws Exception {
        User admin = new User();
        admin.setUsername("weak_admin_p0");
        admin.setPassword(passwordEncoder.encode("123456"));
        admin.setNickname("弱口令管理员");
        admin.setStatus(1);
        admin.setIsAdmin(1);
        admin.setUserKind(2);
        admin.setIsSuper(1);
        admin.setPermissions("*");
        admin.setMustChangePwd(1);
        userService.save(admin);
        assertThat(guard.matchesDefaultWeakPassword(admin.getPassword())).isTrue();

        String token = jwtUtils.generateToken(admin.getUserId(), admin.getUsername(), 1);
        mockMvc.perform(get("/api/user/list").header("token", token))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("首次登录必须修改默认密码"));

        mockMvc.perform(get("/api/user/info").header("token", token))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(put("/api/user/password")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"123456\",\"newPassword\":\"StrongPass9\"}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/user/list").header("token", token))
                .andExpect(jsonPath("$.code").value(200));
    }
}
