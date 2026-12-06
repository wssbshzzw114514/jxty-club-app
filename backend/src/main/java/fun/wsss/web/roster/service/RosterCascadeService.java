package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.roster.entity.SchoolClass;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.SchoolClassMapper;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 花名册级联清理（v1.11）
 *
 * <p><b>为什么需要这个服务</b>：v1.11 之前，「花名册」与「学生账号 / 社团成员 / 签到记录 / 班级名单」
 * 是几条互不相关的删除路径——
 * <ul>
 *   <li>删除花名册行只删 {@code student_roster}，{@code sys_user(username=stu_{id})} 留着；</li>
 *   <li>重置花名册只清 {@code student_roster}，{@code school_class}（班级名单）留着；</li>
 *   <li>重置社团只清 {@code team}，{@code member} 与 {@code attendance_record} 留着。</li>
 * </ul>
 * 结果就是管理员「先重置、再重新导入」，考勤名单里仍然挂着上一轮的人（截图报障的核心原因）。
 *
 * <p>这里把几条路径收口成一处：任何删除 / 重置花名册的操作，都同步清掉派生数据；
 * 另外提供一次性的「孤儿数据体检 + 清理」，供已经产生脏数据的老库自救。
 *
 * <p><b>为什么全用 Java 判断而不写 SQL JOIN</b>：学生账号与花名册的对应关系是
 * 字符串拼接 {@code 'stu_' + id}，而 H2 的 {@code CAST(id AS CHAR)} 默认长度只有 1
 * （v1.10 踩过一次坑，导致 id=27 被截成 '2'），MySQL 的写法又与 H2 不通用。
 * 因此在内存里解析 id 再比对，跨方言最稳，2579 人规模也完全够快。
 *
 * @author backend-dev（jxty-club-app v1.11）
 */
@Service
public class RosterCascadeService {

    private static final Logger log = LoggerFactory.getLogger(RosterCascadeService.class);

    private static final String STUDENT_PREFIX = "stu_";

    private final StudentRosterMapper rosterMapper;
    private final SchoolClassMapper schoolClassMapper;
    private final UserService userService;
    private final MemberMapper memberMapper;
    private final AttendanceRecordMapper recordMapper;

    public RosterCascadeService(StudentRosterMapper rosterMapper,
                                SchoolClassMapper schoolClassMapper,
                                UserService userService,
                                MemberMapper memberMapper,
                                AttendanceRecordMapper recordMapper) {
        this.rosterMapper = rosterMapper;
        this.schoolClassMapper = schoolClassMapper;
        this.userService = userService;
        this.memberMapper = memberMapper;
        this.recordMapper = recordMapper;
    }

    /* ==================== 删除 / 清空 ==================== */

    /**
     * 删除一批花名册学生，并级联清掉他们的账号、社团关系、签到记录
     *
     * @param rosterIds 花名册ID列表
     * @return {requested, roster, accounts, members, records}
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> deleteStudents(Collection<Long> rosterIds) {
        return deleteStudents(rosterIds, false);
    }

    /**
     * 删除一批花名册学生（可保留签到记录）
     *
     * <p>v1.12：毕业归档场景要「留档」——签到记录是历史证据，不能随毕业清除一起删。
     * {@code keepAttendanceRecords=true} 时只清账号与社团关系、保留 {@code attendance_record}，
     * 之后该生已不在社团，自然不再产生新签到，历史记录完整保留可查。
     *
     * @param rosterIds 花名册ID列表
     * @param keepAttendanceRecords true=保留签到记录（毕业归档）；false=连同签到一起删（重置/删除学生）
     * @return {requested, roster, accounts, members, records}
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> deleteStudents(Collection<Long> rosterIds, boolean keepAttendanceRecords) {
        Map<String, Object> stats = emptyStats();
        if (rosterIds == null || rosterIds.isEmpty()) {
            return stats;
        }
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(rosterIds));
        stats.put("requested", ids.size());

        List<Long> userIds = studentUserIdsOf(ids);
        if (!userIds.isEmpty()) {
            int members = memberMapper.delete(new QueryWrapper<Member>().lambda()
                    .in(Member::getUserId, userIds));
            int records = keepAttendanceRecords ? 0
                    : recordMapper.delete(new QueryWrapper<AttendanceRecord>().lambda()
                            .in(AttendanceRecord::getUserId, userIds));
            int accounts = userService.remove(new QueryWrapper<User>().lambda()
                    .in(User::getUserId, userIds)) ? userIds.size() : 0;
            stats.put("members", members);
            stats.put("records", records);
            stats.put("accounts", accounts);
        }

        stats.put("roster", rosterMapper.deleteBatchIds(ids));
        // 兼容旧前端与旧测试：deleted 等同实际删掉的花名册条数
        stats.put("deleted", stats.get("roster"));
        log.info("级联删除花名册 {} 人：账号 {}、社团关系 {}、签到 {}",
                stats.get("roster"), stats.get("accounts"), stats.get("members"), stats.get("records"));
        return stats;
    }

    /**
     * 清空整个花名册（重置花名册 / 按学期重建前调用）
     *
     * <p>v1.11：连班级名单（{@code school_class}）一起清掉——这正是用户反复提到的
     * 「重置的时候要连着班级一起重置」。
     *
     * @param grade 年级（null / 空表示全部年级）
     * @return {roster, accounts, members, records, classes}
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> clearRoster(String grade) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        if (grade != null && !grade.isBlank()) {
            query.lambda().eq(StudentRoster::getSemester, grade.trim());
        }
        List<Long> ids = new ArrayList<>();
        for (StudentRoster roster : rosterMapper.selectList(query)) {
            ids.add(roster.getId());
        }
        Map<String, Object> stats = deleteStudents(ids);
        stats.put("classes", clearClasses(grade));
        return stats;
    }

    /**
     * 清理「已经没有任何学生」的空班级（v1.12）
     *
     * <p>毕业归档按学生逐个清除后，某个班可能一个人都不剩，但 {@code school_class}
     * 里还留着这条班级记录，导致「班级名单」「年级筛选」等页面仍然显示这个已经毕业的班。
     * 这里按「年级 + 班级名」比对花名册，把彻底空掉的班级删掉，让全站口径跟着花名册动态变化。
     *
     * @return 删除的班级条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int clearEmptyClasses() {
        List<SchoolClass> empty = orphanClasses();
        if (empty.isEmpty()) {
            return 0;
        }
        List<Long> ids = new ArrayList<>();
        for (SchoolClass item : empty) {
            ids.add(item.getId());
        }
        int removed = schoolClassMapper.deleteBatchIds(ids);
        if (removed > 0) {
            log.info("清理空班级 {} 个（年级+班级已无在册学生）", removed);
        }
        return removed;
    }

    /**
     * 清空班级名单
     *
     * @param grade 年级（null / 空表示全部）
     * @return 删除条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int clearClasses(String grade) {
        QueryWrapper<SchoolClass> query = new QueryWrapper<>();
        if (grade != null && !grade.isBlank()) {
            query.lambda().eq(SchoolClass::getGrade, grade.trim());
        }
        return schoolClassMapper.delete(query);
    }

    /* ==================== 孤儿数据体检 ==================== */

    /**
     * 体检：统计当前库里「花名册已经没了、账号/成员/签到还在」的脏数据
     *
     * @return {orphanAccounts, orphanMembers, orphanRecords, orphanClasses, hasOrphan}
     */
    public Map<String, Object> orphanReport() {
        Set<Long> rosterIds = allRosterIds();
        List<User> orphans = orphanStudentUsers(rosterIds);
        Set<Long> orphanUserIds = new HashSet<>();
        for (User user : orphans) {
            orphanUserIds.add(user.getUserId());
        }

        long orphanMembers = 0;
        long orphanRecords = 0;
        if (!orphanUserIds.isEmpty()) {
            orphanMembers = memberMapper.selectCount(new QueryWrapper<Member>().lambda()
                    .in(Member::getUserId, orphanUserIds));
            orphanRecords = recordMapper.selectCount(new QueryWrapper<AttendanceRecord>().lambda()
                    .in(AttendanceRecord::getUserId, orphanUserIds));
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orphanAccounts", (long) orphans.size());
        data.put("orphanMembers", orphanMembers);
        data.put("orphanRecords", orphanRecords);
        data.put("orphanClasses", (long) orphanClasses().size());
        data.put("hasOrphan", !orphans.isEmpty() || orphanMembers > 0
                || orphanRecords > 0 || !orphanClasses().isEmpty());
        return data;
    }

    /**
     * 清理孤儿数据（已产生脏数据的老库自救）
     *
     * <p>只删「花名册里已经不存在」的学生派生数据；教师 / 管理员账号、
     * 花名册仍在册的学生一律不动。
     *
     * @return {accounts, members, records, classes}
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> purgeOrphans() {
        Set<Long> rosterIds = allRosterIds();
        List<User> orphans = orphanStudentUsers(rosterIds);
        Map<String, Object> stats = emptyStats();
        if (!orphans.isEmpty()) {
            List<Long> userIds = new ArrayList<>();
            for (User user : orphans) {
                userIds.add(user.getUserId());
            }
            int members = memberMapper.delete(new QueryWrapper<Member>().lambda()
                    .in(Member::getUserId, userIds));
            int records = recordMapper.delete(new QueryWrapper<AttendanceRecord>().lambda()
                    .in(AttendanceRecord::getUserId, userIds));
            int accounts = userService.remove(new QueryWrapper<User>().lambda()
                    .in(User::getUserId, userIds)) ? userIds.size() : 0;
            stats.put("accounts", accounts);
            stats.put("members", members);
            stats.put("records", records);
        }
        List<SchoolClass> empty = orphanClasses();
        int classes = 0;
        if (!empty.isEmpty()) {
            List<Long> classIds = new ArrayList<>();
            for (SchoolClass item : empty) {
                classIds.add(item.getId());
            }
            classes = schoolClassMapper.deleteBatchIds(classIds);
        }
        stats.put("classes", classes);
        log.info("孤儿数据清理完成：{}", stats);
        return stats;
    }

    /* ==================== 内部实现 ==================== */

    private Map<String, Object> emptyStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("roster", 0);
        stats.put("accounts", 0);
        stats.put("members", 0);
        stats.put("records", 0);
        return stats;
    }

    private Set<Long> allRosterIds() {
        Set<Long> ids = new HashSet<>();
        for (StudentRoster roster : rosterMapper.selectList(null)) {
            ids.add(roster.getId());
        }
        return ids;
    }

    /**
     * 给定花名册ID，找出对应学生账号的 userId
     *
     * <p>只取学生身份（user_kind=0）且非管理员/超管的账号，避免误删同名学生账号。
     */
    private List<Long> studentUserIdsOf(Collection<Long> rosterIds) {
        if (rosterIds == null || rosterIds.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> usernames = new HashSet<>();
        for (Long id : rosterIds) {
            usernames.add(STUDENT_PREFIX + id);
        }
        List<Long> userIds = new ArrayList<>();
        for (User user : studentUsersIn(usernames)) {
            userIds.add(user.getUserId());
        }
        return userIds;
    }

    /**
     * 找出「账号名形如 stu_{id}，但 id 已不在花名册」的学生账号
     */
    private List<User> orphanStudentUsers(Set<Long> rosterIds) {
        List<User> result = new ArrayList<>();
        for (User user : allStudentUsers()) {
            Long rosterId = rosterIdOf(user.getUsername());
            if (rosterId == null) {
                continue;
            }
            if (!rosterIds.contains(rosterId)) {
                result.add(user);
            }
        }
        return result;
    }

    /** 全部学生账号（排除管理员与超管） */
    private List<User> allStudentUsers() {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda()
                .likeRight(User::getUsername, STUDENT_PREFIX)
                .eq(User::getUserKind, UserKindUtils.KIND_STUDENT);
        List<User> list = userService.list(query);
        List<User> result = new ArrayList<>();
        for (User user : list) {
            if (user.getIsAdmin() != null && user.getIsAdmin() == 1) {
                continue;
            }
            if (user.getIsSuper() != null && user.getIsSuper() == 1) {
                continue;
            }
            result.add(user);
        }
        return result;
    }

    /** 指定账号名里的学生账号（排除管理员与超管） */
    private List<User> studentUsersIn(Set<String> usernames) {
        if (usernames.isEmpty()) {
            return new ArrayList<>();
        }
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda()
                .in(User::getUsername, usernames)
                .eq(User::getUserKind, UserKindUtils.KIND_STUDENT);
        List<User> result = new ArrayList<>();
        for (User user : userService.list(query)) {
            if (user.getIsAdmin() != null && user.getIsAdmin() == 1) {
                continue;
            }
            if (user.getIsSuper() != null && user.getIsSuper() == 1) {
                continue;
            }
            result.add(user);
        }
        return result;
    }

    /** stu_27 → 27；不是学生账号返回 null */
    private Long rosterIdOf(String username) {
        if (username == null || !username.startsWith(STUDENT_PREFIX)) {
            return null;
        }
        try {
            return Long.parseLong(username.substring(STUDENT_PREFIX.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 空班级：班级名单里登记了，但该年级下一个人都没有
     *
     * <p>重置花名册之后班级名单还留着，是「重置不彻底」最直观的表现。
     */
    private List<SchoolClass> orphanClasses() {
        Set<String> occupied = new HashSet<>();
        for (StudentRoster roster : rosterMapper.selectList(null)) {
            if (roster.getSemester() == null || roster.getClassName() == null) {
                continue;
            }
            occupied.add(roster.getSemester() + "|" + roster.getClassName());
        }
        List<SchoolClass> result = new ArrayList<>();
        for (SchoolClass item : schoolClassMapper.selectList(null)) {
            String key = item.getGrade() + "|" + item.getName();
            if (!occupied.contains(key)) {
                result.add(item);
            }
        }
        return result;
    }
}
