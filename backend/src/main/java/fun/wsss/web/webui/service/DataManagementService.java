package fun.wsss.web.webui.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.audit.entity.AuditLog;
import fun.wsss.web.audit.mapper.AuditLogMapper;
import fun.wsss.web.config.entity.SysConfig;
import fun.wsss.web.config.mapper.SysConfigMapper;
import fun.wsss.web.leave.entity.LeaveRequest;
import fun.wsss.web.leave.mapper.LeaveRequestMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.news.entity.News;
import fun.wsss.web.news.mapper.NewsMapper;
import fun.wsss.web.report.entity.AttendanceReport;
import fun.wsss.web.report.entity.AttendanceReportItem;
import fun.wsss.web.report.mapper.AttendanceReportItemMapper;
import fun.wsss.web.report.mapper.AttendanceReportMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.signup.entity.Signup;
import fun.wsss.web.signup.mapper.SignupMapper;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.entity.TeamArchive;
import fun.wsss.web.team.mapper.TeamArchiveMapper;
import fun.wsss.web.team.mapper.TeamMapper;
import fun.wsss.web.teamapply.entity.TeamApply;
import fun.wsss.web.teamapply.mapper.TeamApplyMapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.mapper.UserMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 数据备份 / 恢复 / 重置服务
 *
 * <p><b>v1.9：模块化</b>。管理员可以只导出/导入/重置自己关心的那部分数据：
 * <table>
 *   <tr><th>模块 key</th><th>中文名</th><th>覆盖范围</th></tr>
 *   <tr><td>teams</td><td>社团与成员</td><td>社团、成员、已删除社团归档</td></tr>
 *   <tr><td>attendance</td><td>考勤与报表</td><td>场次、签到、请假、报表、报表明细</td></tr>
 *   <tr><td>content</td><td>新闻与申请</td><td>新闻活动、报名、入团/建团申请</td></tr>
 *   <tr><td>roster</td><td>学生花名册</td><td>花名册（学生账号保留）</td></tr>
 *   <tr><td>accounts</td><td>账号与权限</td><td>管理员/教师账号及其权限（学生账号保留）</td></tr>
 *   <tr><td>config</td><td>系统配置</td><td>sys_config 全部键值</td></tr>
 *   <tr><td>audit</td><td>操作日志</td><td>审计日志</td></tr>
 * </table>
 *
 * <p><b>超管保护（硬约束）</b>：无论导入、重置、还是导入的备份里根本没有超管，
 * 当前超管账号（密码、账号名）都会被完整保留并强制恢复为启用 + 全部权限。
 * 这是为了避免“恢复了一份旧备份，结果没有能登录的超管”。
 *
 * <p><b>ID 保真</b>：导入时按备份里的主键恢复数据（而不是重新发号），
 * 否则 member.team_id、attendance_record.session_id 之类的关联会全部错位。
 *
 * @author backend-dev（v1.8 初版 / v1.9 模块化 + 超管保护 + ID 保真）
 */
@Service
public class DataManagementService {

    public static final String MODULE_TEAMS = "teams";
    public static final String MODULE_ATTENDANCE = "attendance";
    public static final String MODULE_CONTENT = "content";
    public static final String MODULE_ROSTER = "roster";
    public static final String MODULE_ACCOUNTS = "accounts";
    public static final String MODULE_CONFIG = "config";
    public static final String MODULE_AUDIT = "audit";

    /** 全部模块（顺序即前端展示顺序） */
    public static final List<String> ALL_MODULES = List.of(
            MODULE_TEAMS, MODULE_ATTENDANCE, MODULE_CONTENT,
            MODULE_ROSTER, MODULE_ACCOUNTS, MODULE_CONFIG, MODULE_AUDIT);

    /** 业务数据模块（不含账号/配置/日志） */
    public static final List<String> BUSINESS_MODULES = List.of(
            MODULE_TEAMS, MODULE_ATTENDANCE, MODULE_CONTENT, MODULE_ROSTER);

    private final TeamMapper teamMapper;
    private final TeamArchiveMapper teamArchiveMapper;
    private final MemberMapper memberMapper;
    private final NewsMapper newsMapper;
    private final SignupMapper signupMapper;
    private final AttendanceSessionMapper sessionMapper;
    private final AttendanceRecordMapper recordMapper;
    private final LeaveRequestMapper leaveRequestMapper;
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final TeamApplyMapper teamApplyMapper;
    private final StudentRosterMapper rosterMapper;
    private final UserMapper userMapper;
    private final SysConfigMapper sysConfigMapper;
    private final AuditLogMapper auditLogMapper;
    private final JdbcTemplate jdbcTemplate;
    private final fun.wsss.web.roster.service.RosterCascadeService rosterCascadeService;
    private final PasswordEncoder passwordEncoder;

    public DataManagementService(TeamMapper teamMapper,
                                 TeamArchiveMapper teamArchiveMapper,
                                 MemberMapper memberMapper,
                                 NewsMapper newsMapper,
                                 SignupMapper signupMapper,
                                 AttendanceSessionMapper sessionMapper,
                                 AttendanceRecordMapper recordMapper,
                                 LeaveRequestMapper leaveRequestMapper,
                                 AttendanceReportMapper reportMapper,
                                 AttendanceReportItemMapper reportItemMapper,
                                 TeamApplyMapper teamApplyMapper,
                                 StudentRosterMapper rosterMapper,
                                 UserMapper userMapper,
                                 SysConfigMapper sysConfigMapper,
                                 AuditLogMapper auditLogMapper,
                                 JdbcTemplate jdbcTemplate,
                                 fun.wsss.web.roster.service.RosterCascadeService rosterCascadeService,
                                 PasswordEncoder passwordEncoder) {
        this.teamMapper = teamMapper;
        this.teamArchiveMapper = teamArchiveMapper;
        this.memberMapper = memberMapper;
        this.newsMapper = newsMapper;
        this.signupMapper = signupMapper;
        this.sessionMapper = sessionMapper;
        this.recordMapper = recordMapper;
        this.leaveRequestMapper = leaveRequestMapper;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.teamApplyMapper = teamApplyMapper;
        this.rosterMapper = rosterMapper;
        this.userMapper = userMapper;
        this.sysConfigMapper = sysConfigMapper;
        this.auditLogMapper = auditLogMapper;
        this.jdbcTemplate = jdbcTemplate;
        this.rosterCascadeService = rosterCascadeService;
        this.passwordEncoder = passwordEncoder;
    }

    /* ==================== 导出 ==================== */

    /**
     * 导出指定模块
     *
     * @param modules 模块 key 列表，空表示全部
     * @return {version, exportedAt, modules, counts, data}
     */
    public Map<String, Object> exportData(List<String> modules) {
        Set<String> selected = normalizeModules(modules);
        Map<String, Object> data = new LinkedHashMap<>();
        Map<String, Object> counts = new LinkedHashMap<>();

        if (selected.contains(MODULE_TEAMS)) {
            data.put("teams", teamMapper.selectList(null));
            data.put("members", memberMapper.selectList(null));
            data.put("archives", teamArchiveMapper.selectList(null));
        }
        if (selected.contains(MODULE_ATTENDANCE)) {
            data.put("sessions", sessionMapper.selectList(null));
            data.put("records", recordMapper.selectList(null));
            data.put("leaves", leaveRequestMapper.selectList(null));
            data.put("reports", reportMapper.selectList(null));
            data.put("reportItems", reportItemMapper.selectList(null));
        }
        if (selected.contains(MODULE_CONTENT)) {
            data.put("news", newsMapper.selectList(null));
            data.put("signups", signupMapper.selectList(null));
            data.put("teamApplies", teamApplyMapper.selectList(null));
        }
        if (selected.contains(MODULE_ROSTER)) {
            data.put("roster", rosterMapper.selectList(null));
        }
        if (selected.contains(MODULE_ACCOUNTS)) {
            // 超管单独放一个字段：导入方即使想覆盖也覆盖不了
            QueryWrapper<User> adminQuery = new QueryWrapper<>();
            adminQuery.lambda().and(w -> w.eq(User::getIsAdmin, 1)
                    .or().ne(User::getUserKind, 0));
            List<User> accounts = userMapper.selectList(adminQuery).stream()
                    .filter(u -> u.getIsSuper() == null || u.getIsSuper() != 1)
                    .toList();
            // v2.1.3 P0-02：备份 JSON 不得含密码哈希与密保答案哈希
            data.put("accounts", sanitizeForExport(accounts));
            data.put("superAdmins", sanitizeForExport(snapshotSuperAdmins()));
        }
        if (selected.contains(MODULE_CONFIG)) {
            data.put("configs", sysConfigMapper.selectList(null));
        }
        if (selected.contains(MODULE_AUDIT)) {
            data.put("auditLogs", auditLogMapper.selectList(null));
        }

        data.forEach((key, value) -> counts.put(key, value instanceof List<?> list ? list.size() : 0));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("version", "v1.9");
        result.put("exportedAt", java.time.LocalDateTime.now().toString());
        result.put("modules", new ArrayList<>(selected));
        result.put("counts", counts);
        result.put("data", data);
        return result;
    }

    /* ==================== 导入 ==================== */

    /**
     * 导入指定模块：先清空所选模块的数据，再按备份重建
     *
     * @param payload 导出的 JSON（含 data 与 modules）
     * @param modules 本次要导入的模块（空则取 payload.modules；再空则全部）
     * @return 各模块重建条数
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importData(Map<String, Object> payload, List<String> modules) {
        if (payload == null || payload.isEmpty()) {
            throw new IllegalArgumentException("导入内容为空，请选择导出的备份文件");
        }
        Object rawData = payload.get("data");
        if (!(rawData instanceof Map)) {
            throw new IllegalArgumentException("备份文件格式不正确：缺少 data 节点（请使用本系统导出的备份）");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) rawData;

        List<String> fromFile = asStringList(payload.get("modules"));
        Set<String> selected = normalizeModules(
                modules != null && !modules.isEmpty() ? modules : fromFile);
        // v2.1.2 S-13：导入前预检所选模块与所需 data 节点，任何缺失都直接拒绝，原库零改动
        preflightImport(payload, data, fromFile, selected);

        // 超管快照：清库前抓一份，重建后原样恢复
        List<User> superSnapshot = snapshotSuperAdmins();
        // v2.1.3 P0-02：脱敏备份不含密码哈希，清库前先快照现有凭据供重建时沿用
        Map<String, User> existingCredentials = credentialSnapshot();

        clearModules(selected);
        Map<String, Object> stats = new LinkedHashMap<>();
        rebuildModules(data, selected, stats, existingCredentials);
        restoreSuperAdmins(superSnapshot);
        return stats;
    }

    /** 每个模块在备份 data 节点中必须存在的键 */
    private static final Map<String, List<String>> MODULE_REQUIRED_KEYS = Map.of(
            MODULE_TEAMS, List.of("teams", "members", "archives"),
            MODULE_ATTENDANCE, List.of("sessions", "records", "leaves", "reports", "reportItems"),
            MODULE_CONTENT, List.of("news", "signups", "teamApplies"),
            MODULE_ROSTER, List.of("roster"),
            MODULE_ACCOUNTS, List.of("accounts", "superAdmins"),
            MODULE_CONFIG, List.of("configs"),
            MODULE_AUDIT, List.of("auditLogs"));

    /**
     * v2.1.2 S-13：预检备份完整性，避免导入半份 JSON 时先清空勾选模块再静默跳过缺失数据。
     */
    private void preflightImport(Map<String, Object> payload, Map<String, Object> data,
                                 List<String> fromFile, Set<String> selected) {
        if (!fromFile.isEmpty()) {
            Set<String> backupModules = new LinkedHashSet<>(fromFile);
            List<String> outOfRange = selected.stream()
                    .filter(m -> !backupModules.contains(m)).toList();
            if (!outOfRange.isEmpty()) {
                throw new IllegalArgumentException("备份文件仅包含模块 "
                        + backupModules + "，所选模块 " + outOfRange + " 不在备份范围内，原库未做任何改动");
            }
        }
        List<String> missing = new ArrayList<>();
        for (String module : selected) {
            for (String key : MODULE_REQUIRED_KEYS.getOrDefault(module, List.of())) {
                if (!(data.get(key) instanceof List<?>)) {
                    missing.add(module + "." + key);
                }
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("备份文件缺少必要数据节点："
                    + String.join("、", missing) + "，为保护现有数据已取消导入，原库未做任何改动");
        }
    }

    /* ==================== 重置 ==================== */

    /**
     * 重置指定模块（清空，不再回填种子数据）
     *
     * <p>超管账号无论选择哪些模块都会保留；系统配置清空后按代码内置默认值生效。
     *
     * @param modules 模块 key 列表，空表示全部业务模块
     * @return 统计
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> resetData(List<String> modules) {
        Set<String> selected = normalizeModules(modules);
        List<User> superSnapshot = snapshotSuperAdmins();
        clearModules(selected);
        restoreSuperAdmins(superSnapshot);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("modules", new ArrayList<>(selected));
        stats.put("cleared", true);
        return stats;
    }

    /** 兼容旧调用：重置全部业务数据（社团/考勤/内容/花名册），账号配置日志保留 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> resetBusinessData() {
        return resetData(new ArrayList<>(BUSINESS_MODULES));
    }

    /* ==================== 概览 ==================== */

    /**
     * 数据模块清单：前端据此渲染勾选项（名称 + 说明 + 当前条数）
     *
     * @return [{key, name, description, count}]
     */
    public List<Map<String, Object>> moduleCatalog() {
        Map<String, Object> counts = overview();
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(moduleInfo(MODULE_TEAMS, "社团与成员", "社团档案、成员关系、已删除社团归档", counts.get("teams")));
        list.add(moduleInfo(MODULE_ATTENDANCE, "考勤与报表",
                "考勤场次、签到记录、请假、报表快照", counts.get("sessions")));
        list.add(moduleInfo(MODULE_CONTENT, "新闻与申请", "新闻/活动/公告、报名、入团与建团申请", counts.get("news")));
        list.add(moduleInfo(MODULE_ROSTER, "学生花名册", "全部学生名单（学生账号另行保留）", counts.get("roster")));
        list.add(moduleInfo(MODULE_ACCOUNTS, "账号与权限",
                "管理员与教师账号、权限分配（学生账号与超管永不删除）", counts.get("accounts")));
        list.add(moduleInfo(MODULE_CONFIG, "系统配置", "首页文案、报表周期等键值配置", counts.get("configs")));
        list.add(moduleInfo(MODULE_AUDIT, "操作日志", "审计日志（可清空）", counts.get("auditLogs")));
        return list;
    }

    private Map<String, Object> moduleInfo(String key, String name, String description, Object count) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("key", key);
        item.put("name", name);
        item.put("description", description);
        item.put("count", count == null ? 0 : count);
        item.put("danger", !MODULE_CONFIG.equals(key));
        return item;
    }

    /**
     * 当前数据概览（重置前让管理员看清楚会被清掉什么）
     */
    public Map<String, Object> overview() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("teams", teamMapper.selectCount(null));
        data.put("members", memberMapper.selectCount(null));
        data.put("news", newsMapper.selectCount(null));
        data.put("signups", signupMapper.selectCount(null));
        data.put("sessions", sessionMapper.selectCount(null));
        data.put("records", recordMapper.selectCount(null));
        data.put("leaves", leaveRequestMapper.selectCount(null));
        data.put("reports", reportMapper.selectCount(null));
        data.put("roster", rosterMapper.selectCount(null));
        data.put("archives", teamArchiveMapper.selectCount(null));

        QueryWrapper<User> adminQuery = new QueryWrapper<>();
        adminQuery.lambda().and(w -> w.eq(User::getIsAdmin, 1).or().ne(User::getUserKind, 0));
        data.put("accounts", userMapper.selectCount(adminQuery));
        data.put("configs", sysConfigMapper.selectCount(null));
        data.put("auditLogs", auditLogMapper.selectCount(null));
        // 超管数量与账号名：页面上明确告诉管理员“这些一定保留”
        List<User> supers = snapshotSuperAdmins();
        data.put("superAdmins", supers.stream().map(User::getUsername).toList());
        return data;
    }

    /* ==================== 内部实现 ==================== */

    private Set<String> normalizeModules(List<String> modules) {
        if (modules == null || modules.isEmpty()) {
            return new LinkedHashSet<>(ALL_MODULES);
        }
        Set<String> selected = new LinkedHashSet<>();
        for (String raw : modules) {
            if (raw == null) {
                continue;
            }
            String key = raw.trim();
            if (ALL_MODULES.contains(key)) {
                selected.add(key);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("没有选择任何数据模块");
        }
        return selected;
    }

    private List<String> asStringList(Object raw) {
        List<String> list = new ArrayList<>();
        if (raw instanceof List<?> items) {
            for (Object item : items) {
                if (item != null) {
                    list.add(String.valueOf(item));
                }
            }
        }
        return list;
    }

    /**
     * 清空所选模块（顺序：先子表后主表）
     */
    private void clearModules(Set<String> selected) {
        if (selected.contains(MODULE_ATTENDANCE)) {
            recordMapper.delete(new QueryWrapper<>());
            reportItemMapper.delete(new QueryWrapper<>());
            sessionMapper.delete(new QueryWrapper<>());
            leaveRequestMapper.delete(new QueryWrapper<>());
            reportMapper.delete(new QueryWrapper<>());
        }
        if (selected.contains(MODULE_TEAMS)) {
            memberMapper.delete(new QueryWrapper<>());
            teamArchiveMapper.delete(new QueryWrapper<>());
            teamMapper.delete(new QueryWrapper<>());
        }
        if (selected.contains(MODULE_CONTENT)) {
            signupMapper.delete(new QueryWrapper<>());
            newsMapper.delete(new QueryWrapper<>());
            teamApplyMapper.delete(new QueryWrapper<>());
        }
        if (selected.contains(MODULE_ROSTER)) {
            // v1.11：重置花名册必须「连坐」——学生账号（stu_*）、社团成员关系、
            // 签到记录、班级名单（school_class）一起清。
            // 以前只删 student_roster，其余全留着，于是重新导入花名册后
            // 考勤名单里还是上一轮的人，管理员看起来就像「没重置干净」。
            rosterCascadeService.clearRoster(null);
        }
        if (selected.contains(MODULE_ACCOUNTS)) {
            // 只清管理员/教师账号：超管与学生账号（stu_*）永不删除
            jdbcTemplate.update("DELETE FROM sys_user WHERE (is_admin = 1 OR user_kind <> 0)"
                    + " AND (is_super IS NULL OR is_super <> 1)");
        }
        if (selected.contains(MODULE_CONFIG)) {
            sysConfigMapper.delete(new QueryWrapper<>());
        }
        if (selected.contains(MODULE_AUDIT)) {
            auditLogMapper.delete(new QueryWrapper<>());
        }
    }

    /**
     * 按备份重建数据（主键保真）
     */
    @SuppressWarnings("unchecked")
    private void rebuildModules(Map<String, Object> data, Set<String> selected, Map<String, Object> stats,
                                Map<String, User> existingCredentials) {
        if (selected.contains(MODULE_TEAMS)) {
            stats.put("teams", rebuild(data.get("teams"), Team.class, teamMapper));
            stats.put("members", rebuild(data.get("members"), Member.class, memberMapper));
            stats.put("archives", rebuild(data.get("archives"), TeamArchive.class, teamArchiveMapper));
        }
        if (selected.contains(MODULE_ATTENDANCE)) {
            stats.put("sessions", rebuild(data.get("sessions"), AttendanceSession.class, sessionMapper));
            stats.put("records", rebuild(data.get("records"), AttendanceRecord.class, recordMapper));
            stats.put("leaves", rebuild(data.get("leaves"), LeaveRequest.class, leaveRequestMapper));
            stats.put("reports", rebuild(data.get("reports"), AttendanceReport.class, reportMapper));
            stats.put("reportItems", rebuild(data.get("reportItems"), AttendanceReportItem.class, reportItemMapper));
        }
        if (selected.contains(MODULE_CONTENT)) {
            stats.put("news", rebuild(data.get("news"), News.class, newsMapper));
            stats.put("signups", rebuild(data.get("signups"), Signup.class, signupMapper));
            stats.put("teamApplies", rebuild(data.get("teamApplies"), TeamApply.class, teamApplyMapper));
        }
        if (selected.contains(MODULE_ROSTER)) {
            stats.put("roster", rebuild(data.get("roster"), StudentRoster.class, rosterMapper));
        }
        if (selected.contains(MODULE_ACCOUNTS)) {
            List<User> supers = snapshotSuperAdmins();
            Set<String> superNames = new LinkedHashSet<>();
            supers.forEach(u -> superNames.add(u.getUsername()));
            List<User> imported = asList(data.get("accounts"), User.class);
            int n = 0;
            for (User user : imported) {
                // 备份里的超管一律不覆盖现有超管
                if (user.getUsername() != null && superNames.contains(user.getUsername())) {
                    continue;
                }
                user.setIsSuper(0);
                // v2.1.3 P0-02：脱敏备份不含密码哈希；已有账号保留原凭据，
                // 新账号写入不可猜测的随机哈希并强制首登改密，避免导入后空密码或弱口令
                if (user.getPassword() == null || user.getPassword().isBlank()) {
                    User existing = existingCredentials.get(credentialKey(user));
                    if (existing != null) {
                        user.setPassword(existing.getPassword());
                        user.setSecurityAnswerHash(existing.getSecurityAnswerHash());
                    } else {
                        user.setPassword(passwordEncoder.encode(
                                java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID()));
                        user.setMustChangePwd(1);
                    }
                }
                insertKeepId(userMapper, user);
                n++;
            }
            stats.put("accounts", n);
        }
        if (selected.contains(MODULE_CONFIG)) {
            List<SysConfig> configs = asList(data.get("configs"), SysConfig.class);
            int n = 0;
            for (SysConfig config : configs) {
                sysConfigMapper.insert(config);
                n++;
            }
            stats.put("configs", n);
        }
        if (selected.contains(MODULE_AUDIT)) {
            List<AuditLog> logs = asList(data.get("auditLogs"), AuditLog.class);
            int n = 0;
            for (AuditLog log : logs) {
                insertKeepId(auditLogMapper, log);
                n++;
            }
            stats.put("auditLogs", n);
        }
    }

    private <T> int rebuild(Object raw, Class<T> type, BaseMapper<T> mapper) {
        List<T> list = asList(raw, type);
        int n = 0;
        for (T item : list) {
            insertKeepId(mapper, item);
            n++;
        }
        return n;
    }

    /**
     * 插入并保留备份里的主键：先插入（自增发号），再把 id 改回原值
     *
     * <p>关联表（member.team_id / record.session_id）存的是旧主键，
     * 不保真就会全部错位，所以这一步不能省。
     */
    private <T> void insertKeepId(BaseMapper<T> mapper, T entity) {
        TableInfo info = TableInfoHelper.getTableInfo(entity.getClass());
        if (info == null || info.getKeyProperty() == null) {
            mapper.insert(entity);
            return;
        }
        String keyProperty = info.getKeyProperty();
        Object oldId = readProperty(entity, keyProperty);
        mapper.insert(entity);
        Object newId = readProperty(entity, keyProperty);
        if (oldId == null || oldId.equals(newId)) {
            return;
        }
        jdbcTemplate.update("UPDATE " + info.getTableName() + " SET " + info.getKeyColumn() + " = ? WHERE "
                + info.getKeyColumn() + " = ?", oldId, newId);
        writeProperty(entity, keyProperty, oldId);
    }

    private Object readProperty(Object bean, String property) {
        try {
            Method getter = bean.getClass().getMethod("get" + capitalize(property));
            return getter.invoke(bean);
        } catch (Exception e) {
            return null;
        }
    }

    private void writeProperty(Object bean, String property, Object value) {
        try {
            Method getter = bean.getClass().getMethod("get" + capitalize(property));
            Method setter = bean.getClass().getMethod("set" + capitalize(property), getter.getReturnType());
            setter.invoke(bean, value);
        } catch (Exception ignore) {
            // 保真失败不影响主流程，关联错位由导入结果自检提示
        }
    }

    private String capitalize(String text) {
        return text == null || text.isEmpty() ? text
                : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    /** 导出的账号列表剔除密码哈希与密保答案哈希（内部快照仍保留原值用于恢复） */
    private List<User> sanitizeForExport(List<User> users) {
        List<User> safe = new ArrayList<>();
        if (users == null) {
            return safe;
        }
        for (User user : users) {
            User copy = new User();
            org.springframework.beans.BeanUtils.copyProperties(user, copy);
            copy.setPassword(null);
            copy.setSecurityAnswerHash(null);
            safe.add(copy);
        }
        return safe;
    }

    /** 清库前快照所有账号凭据，重建脱敏备份时按 (username, user_kind) 原样恢复 */
    private Map<String, User> credentialSnapshot() {
        Map<String, User> map = new LinkedHashMap<>();
        for (User user : userMapper.selectList(null)) {
            if (user.getUsername() != null) {
                map.putIfAbsent(credentialKey(user), user);
            }
        }
        return map;
    }

    private static String credentialKey(User user) {
        return user.getUsername() + "|" + (user.getUserKind() == null ? 0 : user.getUserKind());
    }

    /** 当前所有超管账号快照（密码原样保留） */
    private List<User> snapshotSuperAdmins() {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getIsSuper, 1);
        return new ArrayList<>(userMapper.selectList(query));
    }

    /**
     * 恢复超管：账号不存在就按原用户名补回，存在则强制修正为启用 + 全部权限
     */
    private void restoreSuperAdmins(List<User> snapshot) {
        if (snapshot == null || snapshot.isEmpty()) {
            // 库里本来就没有超管：把最早的管理员提升为超管，避免无人可登录
            QueryWrapper<User> query = new QueryWrapper<>();
            query.lambda().eq(User::getIsAdmin, 1).orderByAsc(User::getUserId).last("LIMIT 1");
            User fallback = userMapper.selectOne(query);
            if (fallback != null) {
                fallback.setIsSuper(1);
                fallback.setIsAdmin(1);
                fallback.setStatus(1);
                fallback.setPermissions("*");
                userMapper.updateById(fallback);
            }
            return;
        }
        for (User superAdmin : snapshot) {
            QueryWrapper<User> query = new QueryWrapper<>();
            query.lambda().eq(User::getUsername, superAdmin.getUsername()).last("LIMIT 1");
            User existing = userMapper.selectOne(query);
            if (existing == null) {
                superAdmin.setIsAdmin(1);
                superAdmin.setIsSuper(1);
                superAdmin.setStatus(1);
                superAdmin.setPermissions("*");
                userMapper.insert(superAdmin);
                continue;
            }
            existing.setIsAdmin(1);
            existing.setIsSuper(1);
            existing.setStatus(1);
            existing.setPermissions("*");
            existing.setUserKind(2);
            userMapper.updateById(existing);
        }
    }

    /**
     * 把 JSON 数组转成实体列表（用 Jackson 的树模型转换，避免逐字段手写）
     */
    private <T> List<T> asList(Object raw, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return result;
        }
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        mapper.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        for (Object item : list) {
            try {
                result.add(mapper.convertValue(item, type));
            } catch (Exception ignore) {
                // 单条转换失败就跳过这一条，不影响其余数据
            }
        }
        return result;
    }
}
