package fun.wsss.web.v18;

import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * v1.8 考勤二维码（需求 5）
 *
 * <p>网页管理端发起考勤后展示二维码，成员用手机客户端扫码签到。
 * 二维码内容与手机端一致：{@code attend://{qrToken}}。
 */
class AttendanceQrCodeTest extends AbstractIntegrationTest {

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    private AttendanceSession newSession(Team team, String qrToken) {
        AttendanceSession session = new AttendanceSession();
        session.setTeamId(team.getId());
        session.setTitle("二维码场次");
        session.setCode("246810");
        session.setQrToken(qrToken);
        session.setStatus(1);
        session.setStartTime(new Date());
        session.setEndTime(new Date(System.currentTimeMillis() + 3600_000L));
        session.setCreateTime(new Date());
        sessionMapper.insert(session);
        return session;
    }

    @Test
    void managerCanGetQrCodePng() throws Exception {
        Team team = newTeam("二维码社");
        User president = newUser("qr_pres", "社长");
        newMember(team.getId(), president.getUserId(), 2);
        AttendanceSession session = newSession(team, "abc123def456");

        byte[] body = mockMvc.perform(get("/api/attendance/session/" + session.getId() + "/qrcode")
                        .header("token", token(president.getUserId(), 0)))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .content().contentTypeCompatibleWith(MediaType.IMAGE_PNG))
                .andReturn().getResponse().getContentAsByteArray();

        // PNG 魔数
        Assertions.assertTrue(body.length > 100, "二维码图片不应为空");
        Assertions.assertEquals((byte) 0x89, body[0]);
        Assertions.assertEquals('P', body[1]);
        Assertions.assertEquals('N', body[2]);
        Assertions.assertEquals('G', body[3]);
    }

    @Test
    void normalMemberCanNotGetQrCode() throws Exception {
        Team team = newTeam("二维码社2");
        User member = newUser("qr_member", "普通成员");
        newMember(team.getId(), member.getUserId(), 0);
        AttendanceSession session = newSession(team, "token123456789");

        mockMvc.perform(get("/api/attendance/session/" + session.getId() + "/qrcode")
                        .header("token", token(member.getUserId(), 0)))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCanNotGetQrCode() throws Exception {
        Team team = newTeam("二维码社3");
        AttendanceSession session = newSession(team, "token987654321");

        // 未登录时由 AuthInterceptor 拦下：HTTP 仍是 200，业务码 401（项目统一约定）
        mockMvc.perform(get("/api/attendance/session/" + session.getId() + "/qrcode"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value(401));
    }

    @Test
    void missingSessionReturnsNotFound() throws Exception {
        Team team = newTeam("二维码社4");
        User president = newUser("qr_pres2", "社长二");
        newMember(team.getId(), president.getUserId(), 2);

        mockMvc.perform(get("/api/attendance/session/999999/qrcode")
                        .header("token", token(president.getUserId(), 0)))
                .andExpect(status().isNotFound());
    }
}
