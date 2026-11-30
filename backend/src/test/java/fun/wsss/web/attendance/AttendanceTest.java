package fun.wsss.web.attendance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 考勤：三种签到方式（签到码/二维码/手动）、重复签到、过期/越权、迟到判定、实时名单。
 */
class AttendanceTest extends AbstractIntegrationTest {

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    @Autowired
    private fun.wsss.web.attendance.mapper.AttendanceRecordMapper recordMapper;

    @Autowired
    private ObjectMapper objectMapper;

    private Long presidentId;
    private Long teacherId;
    private Long studentA;
    private Long studentB;
    private Long teamId;

    @BeforeEach
    void setup() {
        presidentId = newUser("at_president", "社长").getUserId();
        teacherId = newUser("at_teacher", "指导老师").getUserId();
        studentA = newUser("at_stu_a", "学生甲").getUserId();
        studentB = newUser("at_stu_b", "学生乙").getUserId();
        teamId = newTeam("考勤测试社").getId();
        newMember(teamId, presidentId, 2);
        newMember(teamId, teacherId, 3);
        newMember(teamId, studentA, 0);
        newMember(teamId, studentB, 0);
    }

    private String createSession(long creatorId, String title, int minutes) throws Exception {
        String json = mockMvc.perform(post("/api/attendance/session")
                        .header("token", token(creatorId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + ",\"title\":\"" + title + "\",\"minutes\":" + minutes + ",\"lateMinutes\":5}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.code").isString())
                .andExpect(jsonPath("$.data.qrToken").isString())
                .andExpect(jsonPath("$.data.serverTime").isString())
                .andReturn().getResponse().getContentAsString();
        return json;
    }

    @Test
    void createSessionRequiresManager() throws Exception {
        // 普通学生发起 → 403
        mockMvc.perform(post("/api/attendance/session")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + ",\"title\":\"x\",\"minutes\":30}"))
                .andExpect(jsonPath("$.code").value(403));

        // 社长可以
        createSession(presidentId, "第一次例会", 30);
        // 指导教师（role=3）也可以
        createSession(teacherId, "第二次例会", 30);
    }

    @Test
    void checkinByCodeAndQrAndDuplicate() throws Exception {
        String json = createSession(presidentId, "签到测试", 30);
        JsonNode data = objectMapper.readTree(json).get("data");
        String code = data.get("code").asText();
        String qrToken = data.get("qrToken").asText();

        // 签到码签到
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.checkinTime").isString());

        // 重复签到
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("已签到"));

        // 二维码签到（另一名成员）
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentB, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + qrToken + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value(1));

        // 错误签到码
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("签到码错误"));

        // 篡改的二维码 token
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrToken\":\"" + qrToken.substring(0, 60) + "ffff\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("二维码无效"));
    }

    @Test
    void expiredSessionReturnsGone() throws Exception {
        String json = createSession(presidentId, "过期场次", 30);
        JsonNode data = objectMapper.readTree(json).get("data");
        Long sessionId = data.get("id").asLong();
        String code = data.get("code").asText();

        // 直接把场次窗口改到过去，模拟过期
        AttendanceSession session = sessionMapper.selectById(sessionId);
        session.setStartTime(new Date(System.currentTimeMillis() - 3600_000L));
        session.setEndTime(new Date(System.currentTimeMillis() - 1800_000L));
        sessionMapper.updateById(session);

        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(jsonPath("$.code").value(410));
    }

    @Test
    void closedSessionCanNotCheckin() throws Exception {
        String json = createSession(presidentId, "提前结束", 30);
        JsonNode data = objectMapper.readTree(json).get("data");
        Long sessionId = data.get("id").asLong();
        String code = data.get("code").asText();

        mockMvc.perform(put("/api/attendance/session/" + sessionId + "/close")
                        .header("token", token(presidentId, 0)))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(jsonPath("$.code").value(410))
                .andExpect(jsonPath("$.msg").value("该场次已结束"));
    }

    @Test
    void lateCheckinIsMarkedStatus2() throws Exception {
        String json = createSession(presidentId, "迟到测试", 30);
        JsonNode data = objectMapper.readTree(json).get("data");
        Long sessionId = data.get("id").asLong();
        String code = data.get("code").asText();

        // 把开始时间改为 10 分钟前（lateMinutes=5），现在签到应记迟到
        AttendanceSession session = sessionMapper.selectById(sessionId);
        session.setStartTime(new Date(System.currentTimeMillis() - 10 * 60_000L));
        session.setEndTime(new Date(System.currentTimeMillis() + 20 * 60_000L));
        sessionMapper.updateById(session);

        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value(2));
    }

    @Test
    void manualCheckinAndRealtimeList() throws Exception {
        String json = createSession(presidentId, "手动点名", 30);
        JsonNode data = objectMapper.readTree(json).get("data");
        Long sessionId = data.get("id").asLong();
        String code = data.get("code").asText();

        // 学生签到（正常）
        mockMvc.perform(post("/api/attendance/checkin")
                        .header("token", token(studentA, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(jsonPath("$.code").value(200));

        // 实时名单：管理端可见应到与已签
        String detail = mockMvc.perform(get("/api/attendance/session/" + sessionId)
                        .header("token", token(presidentId, 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.signed").value(1))
                .andExpect(jsonPath("$.data.serverTime").isString())
                .andReturn().getResponse().getContentAsString();
        JsonNode members = objectMapper.readTree(detail).get("data").get("members");
        // 实时名单应包含 4 名应到成员
        org.assertj.core.api.Assertions.assertThat(members.size()).isEqualTo(4);

        // 手动把出勤改为迟到（模拟事后核对），指导教师（role=3）有权限
        Long recordId = findRecordId(sessionId, studentA);
        mockMvc.perform(put("/api/attendance/record/" + recordId + "/manual")
                        .header("token", token(teacherId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":2}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value(2));

        // 普通学生看实时名单 → 403
        mockMvc.perform(get("/api/attendance/session/" + sessionId)
                        .header("token", token(studentA, 0)))
                .andExpect(jsonPath("$.code").value(403));

        // 我的签到记录
        mockMvc.perform(get("/api/attendance/my")
                        .header("token", token(studentA, 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.records[0].status").value(2));

        // 社团历史场次
        mockMvc.perform(get("/api/attendance/team/" + teamId + "/sessions")
                        .header("token", token(presidentId, 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    private Long findRecordId(Long sessionId, Long userId) {
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<fun.wsss.web.attendance.entity.AttendanceRecord> q =
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        q.lambda().eq(fun.wsss.web.attendance.entity.AttendanceRecord::getSessionId, sessionId)
                .eq(fun.wsss.web.attendance.entity.AttendanceRecord::getUserId, userId);
        return recordMapper.selectOne(q).getId();
    }
}
