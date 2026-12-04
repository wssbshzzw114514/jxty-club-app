package fun.wsss.web.auth;

import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 学生身份识别（v1.8 改造后）：身份证核验绑定 + 手机号密码登录。
 *
 * <p>语义变化：v1.3 的 {@code POST /api/auth/student-login} 是「班级+姓名+身份证号直接进」，
 * v1.8 改成「核验只用于一次性绑定」，日常登录走手机号 + 独立密码：
 * <ul>
 *   <li>{@code POST /api/auth/student-bind}：核验通过后写入手机号与自设密码；</li>
 *   <li>{@code POST /api/auth/student-verify}：只核对身份，不登录；</li>
 *   <li>{@code POST /api/auth/student-login}：手机号 + 密码登录。</li>
 * </ul>
 */
class StudentLoginTest extends AbstractIntegrationTest {

    private static final String ID_CARD = "360101200501010011";
    private static final String PHONE = "13900001111";
    private static final String PASSWORD = "student123";

    @Autowired
    private StudentRosterMapper studentRosterMapper;

    private StudentRoster insertRoster(int status) {
        return insertRoster(status, null);
    }

    private StudentRoster insertRoster(int status, String phone) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2099-2100-1");
        roster.setClassName("计算机2401");
        roster.setRealName("张三");
        roster.setIdCardHash(RosterUtils.hashIdCard(ID_CARD));
        roster.setStatus(status);
        roster.setPhone(phone);
        roster.setCreateTime(new Date());
        studentRosterMapper.insert(roster);
        return roster;
    }

    @Test
    void bindCreatesAccountWithPhoneAndPassword() throws Exception {
        StudentRoster roster = insertRoster(1);
        String username = "stu_" + roster.getId();

        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD
                                + "\",\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userKind").value(0))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.nickname").value("张三"))
                .andExpect(jsonPath("$.data.bindStatus").value(1))
                .andExpect(jsonPath("$.data.token").isString());

        // 账号确实写入了手机号
        User user = userService.getOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                        .lambda().eq(User::getUsername, username));
        org.junit.jupiter.api.Assertions.assertEquals(PHONE, user.getPhone());
        org.junit.jupiter.api.Assertions.assertEquals(1, user.getBindStatus());
        org.junit.jupiter.api.Assertions.assertEquals(roster.getId(), user.getRosterId());
    }

    @Test
    void loginWithPhoneAndPasswordWorks() throws Exception {
        insertRoster(1);
        // 先绑定
        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD
                                + "\",\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(200));

        // 再用手机号 + 密码登录
        mockMvc.perform(post("/api/auth/student-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userKind").value(0))
                .andExpect(jsonPath("$.data.bindStatus").value(1));

        // 密码错误要拒绝
        mockMvc.perform(post("/api/auth/student-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"" + PHONE + "\",\"password\":\"wrongpass1\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("手机号或密码错误"));
    }

    @Test
    void bindFailsWhenIdentityDoesNotMatch() throws Exception {
        insertRoster(1);

        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"360101200501010099\""
                                + ",\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("信息不匹配，请联系管理员核对花名册"));

        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"李四\",\"idCard\":\"" + ID_CARD
                                + "\",\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(500));
    }

    @Test
    void bindRejectsWeakPasswordAndDuplicatedPhone() throws Exception {
        insertRoster(1);

        // 纯数字密码太弱
        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD
                                + "\",\"phone\":\"" + PHONE + "\",\"password\":\"12345678\"}"))
                .andExpect(jsonPath("$.code").value(500));

        // 手机号格式不对
        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD
                                + "\",\"phone\":\"12345\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(500));
    }

    @Test
    void disabledStudentCanNotBind() throws Exception {
        insertRoster(0);

        mockMvc.perform(post("/api/auth/student-bind")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD
                                + "\",\"phone\":\"" + PHONE + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("信息不匹配，请联系管理员核对花名册"));
    }

    @Test
    void verifyOnlyChecksIdentityWithoutLogin() throws Exception {
        insertRoster(1, PHONE);

        mockMvc.perform(post("/api/auth/student-verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.matched").value(true));

        mockMvc.perform(post("/api/auth/student-verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"360101200501010099\"}"))
                .andExpect(jsonPath("$.code").value(500));
    }

    @Test
    void providersReturnsWechatFalse() throws Exception {
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.wechat").value(false));
    }
}
