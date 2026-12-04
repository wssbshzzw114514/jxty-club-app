package fun.wsss.web.v18;

import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.user.entity.User;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.8 手动考勤（需求 5）：管理员可为未签到成员直接点名
 *
 * <p>原先只有 {@code PUT /api/attendance/record/{id}/manual}，只能改已存在的记录；
 * v1.8 新增 {@code POST /api/attendance/session/{id}/manual}，可为还没签到的人新建记录。
 */
class ManualAttendanceTest extends AbstractIntegrationTest {

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    @Autowired
    private AttendanceRecordMapper recordMapper;

    @Autowired
    private MemberMapper memberMapper;

    private AttendanceSession newSession(Team team) {
        AttendanceSession session = new AttendanceSession();
        session.setTeamId(team.getId());
        session.setTitle("手动点名场次");
        session.setCode("654321");
        session.setStatus(1);
        session.setStartTime(new Date());
        session.setEndTime(new Date(System.currentTimeMillis() + 3600_000L));
        session.setCreateTime(new Date());
        sessionMapper.insert(session);
        return session;
    }

    /** 社长账号（role=2），手动考勤由社长执行 */
    private Long presidentId;

    @Test
    void manualMarkCreatesRecordForNotCheckedMember() throws Exception {
        Team team = newTeam("点名社");
        User user = newUser("manual_u1", "点名甲");
        newMember(team.getId(), user.getUserId(), 0);
        presidentId = newUser("manual_pres", "社长").getUserId();
        newMember(team.getId(), presidentId, 2);
        AttendanceSession session = newSession(team);

        mockMvc.perform(post("/api/attendance/session/" + session.getId() + "/manual")
                        .header("token", token(presidentId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + user.getUserId() + ",\"status\":1}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.created").value(true))
                .andExpect(jsonPath("$.data.status").value(1));

        Assertions.assertEquals(1, recordMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AttendanceRecord>()
                        .lambda().eq(AttendanceRecord::getSessionId, session.getId())
                        .eq(AttendanceRecord::getUserId, user.getUserId())));
    }

    @Test
    void manualMarkUpdatesExistingRecord() throws Exception {
        Team team = newTeam("点名社2");
        User user = newUser("manual_u2", "点名乙");
        newMember(team.getId(), user.getUserId(), 0);
        presidentId = newUser("manual_pres2", "社长二").getUserId();
        newMember(team.getId(), presidentId, 2);
        AttendanceSession session = newSession(team);

        // 第一次：出勤
        mockMvc.perform(post("/api/attendance/session/" + session.getId() + "/manual")
                        .header("token", token(presidentId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + user.getUserId() + ",\"status\":1}"))
                .andExpect(jsonPath("$.data.created").value(true));

        // 第二次：改迟到
        mockMvc.perform(post("/api/attendance/session/" + session.getId() + "/manual")
                        .header("token", token(presidentId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + user.getUserId() + ",\"status\":2}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.created").value(false))
                .andExpect(jsonPath("$.data.status").value(2));

        // 仍然只有一条记录
        Assertions.assertEquals(1, recordMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AttendanceRecord>()
                        .lambda().eq(AttendanceRecord::getSessionId, session.getId())));
    }

    @Test
    void manualMarkRejectsNonMember() throws Exception {
        Team team = newTeam("点名社3");
        presidentId = newUser("manual_pres3", "社长三").getUserId();
        newMember(team.getId(), presidentId, 2);
        AttendanceSession session = newSession(team);
        User outsider = newUser("manual_outsider", "外人");

        mockMvc.perform(post("/api/attendance/session/" + session.getId() + "/manual")
                        .header("token", token(presidentId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + outsider.getUserId() + ",\"status\":1}"))
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("该成员不在本社团中"));
    }

    @Test
    void manualMarkRejectsInvalidStatus() throws Exception {
        Team team = newTeam("点名社4");
        User user = newUser("manual_u4", "点名丁");
        newMember(team.getId(), user.getUserId(), 0);
        presidentId = newUser("manual_pres4", "社长四").getUserId();
        newMember(team.getId(), presidentId, 2);
        AttendanceSession session = newSession(team);

        mockMvc.perform(post("/api/attendance/session/" + session.getId() + "/manual")
                        .header("token", token(presidentId, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + user.getUserId() + ",\"status\":9}"))
                .andExpect(jsonPath("$.code").value(500));
    }
}
