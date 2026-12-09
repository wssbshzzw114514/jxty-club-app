package fun.wsss.web.report;

import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.leave.entity.LeaveRequest;
import fun.wsss.web.leave.mapper.LeaveRequestMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.text.SimpleDateFormat;
import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 请假审批 + 考勤报表：请假不计缺勤的统计口径、快照生成与查询权限。
 */
class LeaveReportTest extends AbstractIntegrationTest {

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    @Autowired
    private AttendanceRecordMapper recordMapper;

    @Autowired
    private LeaveRequestMapper leaveRequestMapper;

    private Long presidentId;
    private Long studentA;
    private Long studentB;
    private Long studentC;
    private Long teamId;

    @BeforeEach
    void setup() {
        presidentId = newUser("lr_president", "社长").getUserId();
        studentA = newUser("lr_stu_a", "学生甲").getUserId();
        studentB = newUser("lr_stu_b", "学生乙").getUserId();
        studentC = newUser("lr_stu_c", "学生丙").getUserId();
        teamId = newTeam("报表测试社").getId();
        newMember(teamId, presidentId, 2);
        newMember(teamId, studentA, 0);
        newMember(teamId, studentB, 0);
        newMember(teamId, studentC, 0);
    }

    /**
     * 造一场 1 小时前的场次（窗口已过，便于直接插记录）：
     * A 出勤、B 请假（通过后重叠）、C 无记录无请假（缺勤）
     */
    private Long prepareSessionAndLeave() {
        Date start = new Date(System.currentTimeMillis() - 3600_000L);
        Date end = new Date(System.currentTimeMillis() - 3000_000L);

        AttendanceSession session = new AttendanceSession();
        session.setTeamId(teamId);
        session.setTitle("周报测试场次");
        session.setCreatorId(presidentId);
        session.setStartTime(start);
        session.setEndTime(end);
        session.setLateMinutes(5);
        session.setCode("123456");
        session.setStatus(0);
        session.setCreateTime(start);
        sessionMapper.insert(session);

        AttendanceRecord record = new AttendanceRecord();
        record.setSessionId(session.getId());
        record.setUserId(studentA);
        record.setStatus(1);
        record.setMethod("code");
        record.setCheckinTime(start);
        record.setCreateTime(start);
        recordMapper.insert(record);

        LeaveRequest leave = new LeaveRequest();
        leave.setUserId(studentB);
        leave.setTeamId(teamId);
        leave.setStartTime(new Date(start.getTime() - 60_000L));
        leave.setEndTime(new Date(end.getTime() + 60_000L));
        leave.setReason("家中有事");
        leave.setStatus(0);
        leave.setCreateTime(new Date());
        leaveRequestMapper.insert(leave);

        return session.getId();
    }

    @Test
    void attendanceExportIsDirectWithoutReportSnapshot() throws Exception {
        prepareSessionAndLeave();
        String day = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        String disposition = mockMvc.perform(get("/api/report/attendance-export")
                        .param("teamId", String.valueOf(teamId))
                        .param("from", day)
                        .param("to", day)
                        .header("token", adminToken()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getHeader("Content-Disposition");
        org.assertj.core.api.Assertions.assertThat(java.net.URLDecoder.decode(disposition, java.nio.charset.StandardCharsets.UTF_8))
                .contains("出勤明细");
    }

    @Test
    void leaveApplyAndApproveFlow() throws Exception {
        Long sessionId = prepareSessionAndLeave();

        // 非成员不能请假
        Long outsider = newUser("lr_outsider", "路人").getUserId();
        mockMvc.perform(post("/api/leave/apply")
                        .header("token", token(outsider, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + ",\"startTime\":\"2026-11-01 08:00:00\",\"endTime\":\"2026-11-01 12:00:00\",\"reason\":\"x\"}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("你不是该社团成员"));

        // 成员请假
        mockMvc.perform(post("/api/leave/apply")
                        .header("token", token(studentC, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + teamId + ",\"startTime\":\"2026-11-01 08:00:00\",\"endTime\":\"2026-11-01 12:00:00\",\"reason\":\"看病\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("申请已提交"));

        // 社长审批列表
        String list = mockMvc.perform(get("/api/leave/list")
                        .param("teamId", String.valueOf(teamId))
                        .header("token", token(presidentId, 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode leaves =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(list).get("data");
        Long leaveId = leaves.get(0).get("id").asLong();

        // 普通学生看审批列表 → 403
        mockMvc.perform(get("/api/leave/list")
                        .param("teamId", String.valueOf(teamId))
                        .header("token", token(studentC, 0)))
                .andExpect(jsonPath("$.code").value(403));

        // 通过审批
        mockMvc.perform(put("/api/leave/" + leaveId + "/approve")
                        .header("token", token(presidentId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"同意\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("已通过"));

        // 我的请假
        mockMvc.perform(get("/api/leave/my")
                        .header("token", token(studentC, 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].status").value(1));
    }

    @Test
    void reportCountsLeaveInsteadOfAbsent() throws Exception {
        prepareSessionAndLeave();
        // 通过学生B的请假：直接更新第一条 leave_request
        LeaveRequest leave = leaveRequestMapper.selectList(null).stream()
                .filter(l -> l.getUserId().equals(studentB))
                .findFirst().orElseThrow();
        leave.setStatus(1);
        leave.setReviewerId(presidentId);
        leaveRequestMapper.updateById(leave);

        String from = new SimpleDateFormat("yyyy-MM-dd").format(new Date(System.currentTimeMillis() - 86400_000L));
        String to = new SimpleDateFormat("yyyy-MM-dd").format(new Date());

        // 管理员手动生成报表
        mockMvc.perform(post("/api/report/generate")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"" + from + "\",\"to\":\"" + to + "\"}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.generated").value(1));

        // 管理员查询列表
        String list = mockMvc.perform(get("/api/report/list")
                        .param("from", from)
                        .param("to", to)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andReturn().getResponse().getContentAsString();
        Long reportId = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(list).get("data").get("records").get(0).get("id").asLong();

        // 明细：A 实到，B 请假（不缺勤），C 缺勤
        String detail = mockMvc.perform(get("/api/report/detail/" + reportId)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.items.length()").value(4))
                .andReturn().getResponse().getContentAsString();

        com.fasterxml.jackson.databind.JsonNode items =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(detail).get("data").get("items");
        for (com.fasterxml.jackson.databind.JsonNode item : items) {
            long userId = item.get("userId").asLong();
            if (userId == studentA) {
                org.assertj.core.api.Assertions.assertThat(item.get("attended").asInt()).isEqualTo(1);
                org.assertj.core.api.Assertions.assertThat(item.get("shouldAttend").asInt()).isEqualTo(1);
                org.assertj.core.api.Assertions.assertThat(item.get("rate").asDouble()).isEqualTo(100.0);
            } else if (userId == studentB) {
                org.assertj.core.api.Assertions.assertThat(item.get("leave").asInt()).isEqualTo(1);
                org.assertj.core.api.Assertions.assertThat(item.get("absent").asInt()).isZero();
                // 社长本人应到为 0（未签到也没有请假条）——B 不是社长，所以这里断言 B 的应到
                org.assertj.core.api.Assertions.assertThat(item.get("shouldAttend").asInt()).isEqualTo(1);
            } else if (userId == studentC) {
                org.assertj.core.api.Assertions.assertThat(item.get("absent").asInt()).isEqualTo(1);
                org.assertj.core.api.Assertions.assertThat(item.get("attended").asInt()).isZero();
            }
        }

        // 普通学生无权查报表
        mockMvc.perform(get("/api/report/list")
                        .param("teamId", String.valueOf(teamId))
                        .header("token", token(studentA, 0)))
                .andExpect(jsonPath("$.code").value(403));

        // 社长可查自己社团的快照
        mockMvc.perform(get("/api/report/list")
                        .param("teamId", String.valueOf(teamId))
                        .header("token", token(presidentId, 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void regenerateReplacesOldSnapshot() throws Exception {
        prepareSessionAndLeave();
        String from = new SimpleDateFormat("yyyy-MM-dd").format(new Date(System.currentTimeMillis() - 86400_000L));
        String to = new SimpleDateFormat("yyyy-MM-dd").format(new Date());

        mockMvc.perform(post("/api/report/generate")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"" + from + "\",\"to\":\"" + to + "\"}"))
                .andExpect(jsonPath("$.data.generated").value(1));
        // 同周期重复生成：先删旧快照，总数仍为 1
        mockMvc.perform(post("/api/report/generate")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"from\":\"" + from + "\",\"to\":\"" + to + "\"}"))
                .andExpect(jsonPath("$.data.generated").value(1));

        mockMvc.perform(get("/api/report/list")
                        .param("from", from)
                        .param("to", to)
                        .header("token", adminToken()))
                .andExpect(jsonPath("$.data.total").value(1));
    }
}
