package fun.wsss.web.auth;

import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 学生核验登录：成功自动建号、失败文案、停用拦截、二次登录复用账号、providers。
 */
class StudentLoginTest extends AbstractIntegrationTest {

    private static final String ID_CARD = "360101200501010011";

    @Autowired
    private StudentRosterMapper studentRosterMapper;

    private StudentRoster insertRoster(int status) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester("2099-2100-1");
        roster.setClassName("计算机2401");
        roster.setRealName("张三");
        roster.setIdCardHash(RosterUtils.hashIdCard(ID_CARD));
        roster.setStatus(status);
        roster.setCreateTime(new Date());
        studentRosterMapper.insert(roster);
        return roster;
    }

    @Test
    void studentLoginSuccessCreatesUserAndReturnsUserKind() throws Exception {
        StudentRoster roster = insertRoster(1);
        String username = "stu_" + roster.getId();

        mockMvc.perform(post("/api/auth/student-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userKind").value(0))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.nickname").value("张三"))
                .andExpect(jsonPath("$.data.token").isString());

        // 再次登录复用同一账号
        mockMvc.perform(post("/api/auth/student-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value(username));
    }

    @Test
    void studentLoginFailsWhenInfoNotMatch() throws Exception {
        insertRoster(1);

        mockMvc.perform(post("/api/auth/student-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"360101200501010099\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("信息不匹配，请联系管理员核对花名册"));

        mockMvc.perform(post("/api/auth/student-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"李四\",\"idCard\":\"" + ID_CARD + "\"}"))
                .andExpect(jsonPath("$.code").value(500));
    }

    @Test
    void disabledStudentCanNotLogin() throws Exception {
        insertRoster(0);

        mockMvc.perform(post("/api/auth/student-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"className\":\"计算机2401\",\"realName\":\"张三\",\"idCard\":\"" + ID_CARD + "\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("信息不匹配，请联系管理员核对花名册"));
    }

    @Test
    void providersReturnsWechatFalse() throws Exception {
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.wechat").value(false));
    }
}
