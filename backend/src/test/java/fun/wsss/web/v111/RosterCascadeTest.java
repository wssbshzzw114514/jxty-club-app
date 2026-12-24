package fun.wsss.web.v111;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.roster.entity.SchoolClass;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.SchoolClassMapper;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.SchoolClassService;
import fun.wsss.web.support.AbstractIntegrationTest;
import fun.wsss.web.user.entity.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.11 花名册级联清理：删学生 / 批量删学生 / 批量删班级 / 重置模块 / 孤儿整理。
 *
 * <p>用户报障：「我已经重置了服务器、重新导入花名册，为什么这个人还是存在的？」
 * 根因是三条删除路径各删各的。这里锁死「删花名册必须连带学生账号、社团成员、
 * 签到记录一起走」，并且重置花名册要连班级名单一起清。
 */
class RosterCascadeTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/roster";

    @Autowired
    private StudentRosterMapper rosterMapper;

    @Autowired
    private SchoolClassMapper classMapper;

    @Autowired
    private MemberService memberService;

    @Autowired
    private AttendanceSessionMapper sessionMapper;

    @Autowired
    private AttendanceRecordMapper recordMapper;

    @Autowired
    private SchoolClassService schoolClassService;

    private String admin() {
        // 用一个不会与学生账号主键冲突的 ID
        return token(990021L, 1);
    }

    private StudentRoster student(String grade, String className, String name) {
        StudentRoster roster = new StudentRoster();
        roster.setSemester(grade);
        roster.setClassName(className);
        roster.setRealName(name);
        roster.setGender("1");
        roster.setStudentNo("S" + Math.abs(name.hashCode()));
        // id_card_hash 在 schema 里是 NOT NULL（判重用），这里给个唯一占位值
        roster.setIdCardHash("hash-" + Math.abs(name.hashCode()) + "-" + System.nanoTime());
        roster.setPhone("139" + String.format("%08d", Math.abs(name.hashCode()) % 100000000));
        roster.setStatus(1);
        roster.setCreateTime(new Date());
        rosterMapper.insert(roster);
        return roster;
    }

    /** 场次 code 上有唯一索引，每场给不同的签到码 */
    private int codeSeq = 0;

    /** 造一个与学生花名册绑定的账号 + 社团成员 + 签到记录，模拟"重置后还残留"的数据 */
    private User derivedAccount(StudentRoster roster, Long teamId) {
        User user = newUser("stu_" + roster.getId(), roster.getRealName());
        newMember(teamId, user.getUserId(), 0);
        AttendanceSession session = new AttendanceSession();
        session.setTeamId(teamId);
        session.setTitle("残留场次");
        session.setCreatorId(user.getUserId());
        session.setStartTime(new Date(System.currentTimeMillis() - 7200_000L));
        session.setEndTime(new Date(System.currentTimeMillis() - 3600_000L));
        session.setLateMinutes(5);
        session.setCode(String.format("%06d", ++codeSeq));
        session.setStatus(0);
        session.setCreateTime(new Date());
        sessionMapper.insert(session);

        AttendanceRecord record = new AttendanceRecord();
        record.setSessionId(session.getId());
        record.setUserId(user.getUserId());
        record.setStatus(1);
        record.setMethod("code");
        record.setCheckinTime(new Date());
        recordMapper.insert(record);
        return user;
    }

    private void schoolClass(String grade, String name) {
        SchoolClass schoolClass = new SchoolClass();
        schoolClass.setGrade(grade);
        schoolClass.setName(name);
        schoolClass.setSort(0);
        schoolClass.setStatus(1);
        schoolClass.setCreateTime(new Date());
        classMapper.insert(schoolClass);
    }

    private Long teamId;

    @BeforeEach
    void setup() {
        teamId = newTeam("级联测试社").getId();
    }

    @Test
    @DisplayName("删除单个学生：学生账号、社团成员、签到记录一起清掉")
    void deleteStudentCascades() throws Exception {
        StudentRoster roster = student("24级", "24计算机1班", "级联甲");
        User account = derivedAccount(roster, teamId);

        mockMvc.perform(delete(BASE + "/student/" + roster.getId()).header("token", admin()))
                .andExpect(jsonPath("$.code").value(200));

        assertNull(rosterMapper.selectById(roster.getId()), "花名册应已删除");
        assertNull(userService.getById(account.getUserId()), "学生账号应已删除");
        assertEquals(0, memberService.count(new QueryWrapper<Member>().lambda()
                .eq(Member::getUserId, account.getUserId())), "社团成员应已删除");
        assertEquals(0, recordMapper.selectCount(new QueryWrapper<AttendanceRecord>().lambda()
                .eq(AttendanceRecord::getUserId, account.getUserId())), "签到记录应已删除");
    }

    @Test
    @DisplayName("批量删除学生：返回 deleted 与各项清理条数")
    void batchDeleteCascades() throws Exception {
        StudentRoster a = student("24级", "24计算机1班", "批量甲");
        StudentRoster b = student("24级", "24计算机1班", "批量乙");
        derivedAccount(a, teamId);
        derivedAccount(b, teamId);

        mockMvc.perform(post(BASE + "/batch-delete").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + a.getId() + "," + b.getId() + "]}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.deleted").value(2))
                .andExpect(jsonPath("$.data.accounts").value(2))
                .andExpect(jsonPath("$.data.members").value(2))
                .andExpect(jsonPath("$.data.records").value(2));
    }

    @Test
    @DisplayName("批量删除班级：班里还有学生且没勾「连学生一起删」时跳过并给出原因")
    void batchDeleteClassSkipsNonEmpty() throws Exception {
        schoolClass("24级", "24化工1班");
        schoolClass("24级", "24化工2班");
        student("24级", "24化工1班", "班里有人的甲");

        Long withStudents = classMapper.selectList(new QueryWrapper<SchoolClass>().lambda()
                .eq(SchoolClass::getName, "24化工1班")).get(0).getId();
        Long empty = classMapper.selectList(new QueryWrapper<SchoolClass>().lambda()
                .eq(SchoolClass::getName, "24化工2班")).get(0).getId();

        mockMvc.perform(post(BASE + "/class-list/batch-delete").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + withStudents + "," + empty + "],\"withStudents\":false}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.deleted").value(1))
                .andExpect(jsonPath("$.data.skipped.length()").value(1));

        assertNotNull(classMapper.selectById(withStudents), "有学生的班级不应被删");
        assertNull(classMapper.selectById(empty), "空班级应已删除");
    }

    @Test
    @DisplayName("批量删除班级（连学生）：班级、花名册、学生账号一起清掉")
    void batchDeleteClassWithStudents() throws Exception {
        schoolClass("24级", "24化工3班");
        StudentRoster roster = student("24级", "24化工3班", "连人被删的甲");
        User account = derivedAccount(roster, teamId);
        Long classId = classMapper.selectList(new QueryWrapper<SchoolClass>().lambda()
                .eq(SchoolClass::getName, "24化工3班")).get(0).getId();

        mockMvc.perform(post(BASE + "/class-list/batch-delete").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + classId + "],\"withStudents\":true}"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.deleted").value(1))
                .andExpect(jsonPath("$.data.students").value(1));

        assertNull(classMapper.selectById(classId));
        assertNull(rosterMapper.selectById(roster.getId()));
        assertNull(userService.getById(account.getUserId()));
    }

    @Test
    @DisplayName("孤儿体检 + 一键清理：花名册已删但账号/成员/签到还在时能被识别并清掉")
    void orphanCheckAndPurge() throws Exception {
        // 直接造「只有账号、没有花名册」的孤儿：stu_999999
        User orphan = newUser("stu_999999", "孤儿甲");
        newMember(teamId, orphan.getUserId(), 0);
        AttendanceSession session = new AttendanceSession();
        session.setTeamId(teamId);
        session.setTitle("孤儿场次");
        session.setCreatorId(orphan.getUserId());
        session.setStartTime(new Date(System.currentTimeMillis() - 7200_000L));
        session.setEndTime(new Date(System.currentTimeMillis() - 3600_000L));
        session.setLateMinutes(5);
        session.setCode(String.format("%06d", ++codeSeq));
        session.setStatus(0);
        session.setCreateTime(new Date());
        sessionMapper.insert(session);
        AttendanceRecord record = new AttendanceRecord();
        record.setSessionId(session.getId());
        record.setUserId(orphan.getUserId());
        record.setStatus(1);
        record.setMethod("code");
        record.setCheckinTime(new Date());
        recordMapper.insert(record);
        // 空班级
        schoolClass("24级", "24孤儿班");

        mockMvc.perform(get(BASE + "/orphan-check").header("token", admin()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.hasOrphan").value(true))
                .andExpect(jsonPath("$.data.orphanAccounts").value(1))
                .andExpect(jsonPath("$.data.orphanClasses").value(1));

        // v2.1.2 S-14：高危清理须先完成密码二次确认
        confirmAdminPassword();
        mockMvc.perform(post(BASE + "/orphan-purge").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.accounts").value(1));

        assertNull(userService.getById(orphan.getUserId()), "孤儿账号应已删除");

        mockMvc.perform(get(BASE + "/orphan-check").header("token", admin()))
                .andExpect(jsonPath("$.data.hasOrphan").value(false));
    }

    @Test
    @DisplayName("清空花名册：连班级名单一起清（用户反复提的「重置要连班级一起重置」）")
    void clearRosterAlsoClearsClasses() {
        student("24级", "24机械1班", "清空甲");
        schoolClass("24级", "24机械1班");

        java.util.Map<String, Object> stats = schoolClassService.batchDelete(
                java.util.List.of(classMapper.selectList(new QueryWrapper<SchoolClass>().lambda()
                        .eq(SchoolClass::getName, "24机械1班")).get(0).getId()), true);
        assertEquals(1, stats.get("deleted"));
        assertEquals(0, classMapper.selectCount(new QueryWrapper<SchoolClass>().lambda()
                .eq(SchoolClass::getName, "24机械1班")));
        assertEquals(0, rosterMapper.selectCount(new QueryWrapper<StudentRoster>().lambda()
                .eq(StudentRoster::getClassName, "24机械1班")));
    }

    @Test
    @DisplayName("学生不能被设成指导教师：花名册改角色返回 400")
    void studentCannotBeTeacherRole() throws Exception {
        StudentRoster roster = student("24级", "24机械2班", "角色甲");
        mockMvc.perform(post(BASE + "/" + roster.getId() + "/teams").header("token", admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":\"" + teamId + "\",\"role\":\"3\"}"))
                .andExpect(jsonPath("$.code").value(400));
    }
}
