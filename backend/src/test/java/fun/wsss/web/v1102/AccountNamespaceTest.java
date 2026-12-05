package fun.wsss.web.v1102;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.10.2 回归：教师与管理员账号命名空间分离。
 *
 * <p>报障：教师 xiongruan 建好后，再建同名管理员提示「用户名已存在」。
 * 现在唯一键是 (username, user_kind)，两套账号可以同名，登录按密码 + kind 区分。
 */
class AccountNamespaceTest extends AbstractIntegrationTest {

    /** 建一个真实超管账号并返回其 token（管理员管理接口要求库里 is_super=1） */
    private String superToken(String username) {
        User admin = new User();
        admin.setUsername(username);
        admin.setPassword("$2a$10$abcdefghijklmnopqrstuv");
        admin.setNickname("超管");
        admin.setStatus(1);
        admin.setIsAdmin(1);
        admin.setIsSuper(1);
        admin.setUserKind(UserKindUtils.KIND_ADMIN);
        userService.save(admin);
        return jwtUtils.generateToken(admin.getUserId(), username, 1);
    }

    @Test
    void teacherAndAdminCanShareSameUsername() throws Exception {
        // 先建教师 xiongruan
        mockMvc.perform(post("/api/teacher")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"xiongruan\",\"password\":\"init1234\",\"realName\":\"李一心\"}"))
                .andExpect(jsonPath("$.code").value(200));

        // 再建同名管理员：不应再被教师账号挡住
        mockMvc.perform(post("/api/admin-account")
                        .header("token", superToken("super_ns"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"xiongruan\",\"password\":\"admin123\",\"realName\":\"李一心\"}"))
                .andExpect(jsonPath("$.code").value(200));

        long count = userService.count(new QueryWrapper<User>().lambda().eq(User::getUsername, "xiongruan"));
        Assertions.assertEquals(2, count, "同名教师与管理员应各存一条");

        // 管理员登录（WebUI 传 kind=2）
        mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"xiongruan\",\"password\":\"admin123\",\"kind\":2}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.isAdmin").value(1));

        // 教师登录（客户端不传 kind → 优先非管理员账号）
        mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"xiongruan\",\"password\":\"init1234\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userKind").value(UserKindUtils.KIND_TEACHER));
    }

    @Test
    void duplicateAdminNameIsStillRejectedWithClearMessage() throws Exception {
        String token = superToken("super_ns2");
        mockMvc.perform(post("/api/admin-account")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"adm_dup\",\"password\":\"admin123\",\"realName\":\"甲\"}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/api/admin-account")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"adm_dup\",\"password\":\"admin123\",\"realName\":\"乙\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("用户名「adm_dup」已有管理员账号，请换一个（如 adm_dup_2）"));
    }
}
