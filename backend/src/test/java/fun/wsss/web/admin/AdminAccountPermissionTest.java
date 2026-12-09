package fun.wsss.web.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.2 管理员子账号与细粒度权限：
 * 超管建号、普通管理员 403、模块权限拦截、敏感操作二次校验、禁用后无法登录、
 * 超管不可被修改、改权限后同一 token 立即生效。
 */
class AdminAccountPermissionTest extends AbstractIntegrationTest {

    private static final String ADMIN_ACCOUNT = "/api/admin-account";

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** 直接在库里造一个超管（admin-account 接口要求库里 is_super = 1） */
    private User newSuper(String username) {
        return newAdmin(username, "123456", 1, "*");
    }

    private User newAdmin(String username, String password, int isSuper, String permissions) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setNickname(username);
        user.setSex("0");
        user.setStatus(1);
        user.setIsAdmin(1);
        user.setIsSuper(isSuper);
        user.setUserKind(2);
        user.setPermissions(permissions);
        user.setCreateTime(new Date());
        userService.save(user);
        return user;
    }

    private String tokenOf(User user) {
        return jwtUtils.generateToken(user.getUserId(), user.getUsername(), 1);
    }

    private String loginToken(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString();
    }

    private long createAdmin(String superToken, String username, String permissionsJson) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"123456\",\"realName\":\"普通管理员\","
                + "\"phone\":\"13800000000\",\"permissions\":" + permissionsJson + "}";
        String response = mockMvc.perform(post(ADMIN_ACCOUNT)
                        .header("token", superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("创建成功"))
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        return node.get("data").get("id").asLong();
    }

    private MockMultipartFile rosterCsv() {
        String csv = "班级,姓名,身份证号\n计算机2401,张三,360101200001010011\n";
        return new MockMultipartFile("file", "roster.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void superCanCreateAdminAndRejectsInvalidInput() throws Exception {
        User operator = newSuper("op_create");
        String token = tokenOf(operator);

        String response = mockMvc.perform(post(ADMIN_ACCOUNT)
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_new\",\"password\":\"123456\",\"realName\":\"新管理员\","
                                + "\"phone\":\"13900000000\",\"permissions\":[\"roster\",\"teacher\"]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("创建成功"))
                .andExpect(jsonPath("$.data.username").value("m_new"))
                .andExpect(jsonPath("$.data.realName").value("新管理员"))
                .andExpect(jsonPath("$.data.isSuper").value(0))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.permissions[0]").value("roster"))
                .andExpect(jsonPath("$.data.permissions[1]").value("teacher"))
                // 密码哈希绝不能下发
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long newId = objectMapper.readTree(response).get("data").get("id").asLong();

        // 库里必须是 管理员 / 非超管 / user_kind=2
        User saved = userService.getById(newId);
        org.junit.jupiter.api.Assertions.assertEquals(1, saved.getIsAdmin());
        org.junit.jupiter.api.Assertions.assertEquals(0, saved.getIsSuper());
        org.junit.jupiter.api.Assertions.assertEquals(2, saved.getUserKind());
        org.junit.jupiter.api.Assertions.assertTrue(saved.getPassword().startsWith("$2"));

        // 用户名重复
        mockMvc.perform(post(ADMIN_ACCOUNT)
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_new\",\"password\":\"123456\",\"realName\":\"重复\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("用户名「m_new」已有管理员账号，请换一个（如 m_new_2）"));

        // 未知权限 key
        mockMvc.perform(post(ADMIN_ACCOUNT)
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_bad\",\"password\":\"123456\",\"realName\":\"x\","
                                + "\"permissions\":[\"account\"]}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("权限项不存在"));

        // 密码太短
        mockMvc.perform(post(ADMIN_ACCOUNT)
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_short\",\"password\":\"123\",\"realName\":\"x\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("密码至少 6 位"));
    }

    @Test
    void realNameDefaultsToUsername() throws Exception {
        String token = tokenOf(newSuper("op_no_real_name"));
        mockMvc.perform(post(ADMIN_ACCOUNT)
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_no_name\",\"password\":\"123456\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.realName").value("m_no_name"));
    }

    @Test
    void permissionCatalogExposesEightKeys() throws Exception {
        String token = tokenOf(newSuper("op_catalog"));

        // 防漂移：key 顺序 / 分组 / 敏感标记必须与 APP 端 kPermissionCatalog 完全一致
        // v1.3 起由 8 项扩为 9 项（新增 news 公告发布）
        String[] keys = {"roster", "roster.import", "teacher", "team",
                "attendance", "report", "report.export", "config", "news"};
        String[] groups = {"学生管理", "学生管理", "教师管理", "社团管理",
                "考勤管理", "数据报表", "数据报表", "系统设置", "系统设置"};

        var result = mockMvc.perform(get(ADMIN_ACCOUNT + "/permissions").header("token", token))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(9))
                .andReturn();
        JsonNode items = objectMapper.readTree(
                result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).get("data");
        for (int i = 0; i < keys.length; i++) {
            org.junit.jupiter.api.Assertions.assertEquals(keys[i], items.get(i).get("key").asText());
            org.junit.jupiter.api.Assertions.assertEquals(groups[i], items.get(i).get("group").asText());
            boolean sensitive = i == 1 || i == 6;
            org.junit.jupiter.api.Assertions.assertEquals(sensitive, items.get(i).get("sensitive").asBoolean(),
                    items.get(i).get("key").asText() + " 的 sensitive 标记不对");
            org.junit.jupiter.api.Assertions.assertFalse(items.get(i).get("name").asText().isEmpty());
        }

        // 敏感项必须同时能挂到父模块（前端勾敏感项要自动补父模块）
        org.junit.jupiter.api.Assertions.assertEquals("roster",
                fun.wsss.web.permission.PermissionCatalog.parentOf("roster.import"));
        org.junit.jupiter.api.Assertions.assertEquals("report",
                fun.wsss.web.permission.PermissionCatalog.parentOf("report.export"));
        org.junit.jupiter.api.Assertions.assertEquals(null,
                fun.wsss.web.permission.PermissionCatalog.parentOf("news"));
        org.junit.jupiter.api.Assertions.assertEquals(6,
                java.util.Arrays.stream(groups).distinct().count());
    }

    @Test
    void normalAdminCanNotManageAccounts() throws Exception {
        User normal = newAdmin("m_plain", "123456", 0, "roster");
        String token = tokenOf(normal);

        mockMvc.perform(get(ADMIN_ACCOUNT + "/list").header("token", token))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("仅超级管理员可管理管理员账号"));

        mockMvc.perform(post(ADMIN_ACCOUNT)
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"x1\",\"password\":\"123456\",\"realName\":\"x\"}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("仅超级管理员可管理管理员账号"));

        // 非管理员的普通用户同样进不来
        String studentToken = jwtUtils.generateToken(newUser("stu_a", "学生A").getUserId(), "stu_a", 0);
        mockMvc.perform(get(ADMIN_ACCOUNT + "/list").header("token", studentToken))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void rosterOnlyAdminIsLimitedToItsModule() throws Exception {
        User operator = newSuper("op_module");
        long id = createAdmin(tokenOf(operator), "m_roster", "[\"roster\"]");
        String token = jwtUtils.generateToken(id, "m_roster", 1);

        // 有花名册权限：能看花名册
        mockMvc.perform(get("/api/roster/list").header("token", token))
                .andExpect(jsonPath("$.code").value(200));

        // 没有教师权限：写教师接口被拦
        mockMvc.perform(post("/api/teacher")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_no\",\"password\":\"init1234\",\"realName\":\"无权老师\"}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("没有该模块的操作权限"));

        // 没有教师模块：/api/user/list 这类"管理员专属只读"接口也看不到
        mockMvc.perform(get("/api/user/list").header("token", token))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("没有该模块的操作权限"));

        // 没有配置模块：改软件配置被拦
        mockMvc.perform(put("/api/config")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"home.welcome\":\"hi\"}}"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void sensitiveOperationNeedsSubKey() throws Exception {
        User operator = newSuper("op_sensitive");
        long id = createAdmin(tokenOf(operator), "m_import", "[\"roster\"]");
        String token = jwtUtils.generateToken(id, "m_import", 1);

        // 有 roster 但没有 roster.import：导入被拦
        mockMvc.perform(multipart("/api/roster/import")
                        .file(rosterCsv())
                        .param("mode", "append")
                        .header("token", token))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("没有该模块的操作权限"));

        // 补上 roster.import 后同一 token 立即生效
        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + id)
                        .header("token", tokenOf(operator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissions\":[\"roster.import\"]}"))
                .andExpect(jsonPath("$.code").value(200));

        // 敏感项自动补父模块，因此 roster 也在权限里
        mockMvc.perform(multipart("/api/roster/import")
                        .file(rosterCsv())
                        .param("mode", "append")
                        .header("token", token))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("导入完成"));
    }

    @Test
    void permissionChangeTakesEffectOnSameToken() throws Exception {
        User operator = newSuper("op_live");
        String operatorToken = tokenOf(operator);
        long id = createAdmin(operatorToken, "m_live", "[\"roster\"]");
        String token = jwtUtils.generateToken(id, "m_live", 1);

        // 初始没有 teacher 权限
        mockMvc.perform(post("/api/teacher")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_live1\",\"password\":\"init1234\",\"realName\":\"老师一\"}"))
                .andExpect(jsonPath("$.code").value(403));

        // 超管补授权限，不重新登录
        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + id)
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissions\":[\"roster\",\"teacher\"]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("已保存"));

        mockMvc.perform(post("/api/teacher")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_live1\",\"password\":\"init1234\",\"realName\":\"老师一\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("创建成功"));

        // 再收回权限，同样立即生效
        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + id)
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"permissions\":[\"roster\"]}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/api/teacher")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"t_live2\",\"password\":\"init1234\",\"realName\":\"老师二\"}"))
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void disabledAdminCanNotLogin() throws Exception {
        User operator = newSuper("op_disable");
        String operatorToken = tokenOf(operator);
        long id = createAdmin(operatorToken, "m_disabled", "[\"roster\"]");

        // 禁用前可以登录，且登录返回带 isSuper / permissions
        String loginResponse = loginToken("m_disabled", "123456");
        mockMvc.perform(get("/api/user/info")
                        .header("token", objectMapper.readTree(loginResponse).get("data").get("token").asText()))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_disabled\",\"password\":\"123456\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.isSuper").value(0))
                .andExpect(jsonPath("$.data.permissions[0]").value("roster"));

        // 超管禁用
        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + id + "/status")
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("已禁用"));

        // 禁用后无法登录
        mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_disabled\",\"password\":\"123456\"}"))
                .andExpect(jsonPath("$.msg").value("账号已被禁用"));
    }

    @Test
    void superAdminCanNotBeModified() throws Exception {
        User operator = newSuper("op_protect");
        User another = newSuper("super_target");
        String operatorToken = tokenOf(operator);

        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + another.getUserId())
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"realName\":\"改名\"}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("不能修改超级管理员"));

        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + another.getUserId() + "/password")
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"abcdef\"}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("不能修改超级管理员"));

        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + another.getUserId() + "/status")
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("不能修改超级管理员"));

        mockMvc.perform(delete(ADMIN_ACCOUNT + "/" + another.getUserId()).header("token", operatorToken))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.msg").value("不能修改超级管理员"));

        // 超管自己也不能被自己降级 / 禁用
        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + operator.getUserId() + "/status")
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":0}"))
                .andExpect(jsonPath("$.code").value(403));

        User reloaded = userService.getById(another.getUserId());
        org.junit.jupiter.api.Assertions.assertEquals(1, reloaded.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(1, reloaded.getIsSuper());
    }

    @Test
    void listShowsAdminsWithoutPasswordAndDeleteIsSoft() throws Exception {
        User operator = newSuper("op_list");
        String operatorToken = tokenOf(operator);
        long id = createAdmin(operatorToken, "m_list", "[\"roster\",\"attendance\"]");

        // 超管排在最前，新建的普通管理员第二行
        mockMvc.perform(get(ADMIN_ACCOUNT + "/list").header("token", operatorToken))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].isSuper").value(1))
                .andExpect(jsonPath("$.data[0].password").doesNotExist())
                .andExpect(jsonPath("$.data[1].username").value("m_list"))
                .andExpect(jsonPath("$.data[1].isSuper").value(0))
                .andExpect(jsonPath("$.data[1].permissions[0]").value("roster"))
                .andExpect(jsonPath("$.data[1].permissions[1]").value("attendance"))
                // createTime 与项目其它接口同格式：yyyy-MM-dd HH:mm:ss
                .andExpect(jsonPath("$.data[1].createTime")
                        .value(org.hamcrest.Matchers.matchesPattern("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")));

        // 重置密码
        mockMvc.perform(put(ADMIN_ACCOUNT + "/" + id + "/password")
                        .header("token", operatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"654321\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("密码已重置"));
        loginToken("m_list", "654321");

        // 删除 = 软删（status = 0），并收回权限
        mockMvc.perform(delete(ADMIN_ACCOUNT + "/" + id).header("token", operatorToken))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("已删除"));

        User deleted = userService.getById(id);
        org.junit.jupiter.api.Assertions.assertEquals(0, deleted.getStatus());
        org.junit.jupiter.api.Assertions.assertEquals(0, deleted.getIsAdmin());

        mockMvc.perform(post("/api/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"m_list\",\"password\":\"654321\"}"))
                .andExpect(jsonPath("$.msg").value("账号已被禁用"));
    }
}
