package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.roster.entity.GraduatedArchive;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.GraduatedArchiveMapper;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterSheetParser;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 毕业学生清除与归档（v1.11.1）
 *
 * <p>管理员导入一份「毕业学生名单」（和花名册同样的 Excel / CSV 智能解析），
 * 系统按学号 → 班级+姓名 → 手机号匹配在册学生：
 * <ol>
 *   <li>先把整行花名册 + 社团身份 + 清除时间/操作人写进 {@code graduated_archive}（真实入库）；</li>
 *   <li>再走 {@link RosterCascadeService#deleteStudents} 级联删除花名册、学生账号、
 *       社团成员关系和签到记录，所以学生立刻从花名册与社团里消失；</li>
 *   <li>归档页可分页查询、导出、恢复回花名册。</li>
 * </ol>
 *
 * <p>名单匹配不上时只跳过并在结果里列明原因，不把整批回滚；重复归档同一人也会跳过。
 *
 * @author backend-dev（jxty-club-app v1.11.1）
 */
@Service
public class GraduationArchiveService {

    private static final Logger log = LoggerFactory.getLogger(GraduationArchiveService.class);

    private final StudentRosterMapper rosterMapper;
    private final GraduatedArchiveMapper archiveMapper;
    private final RosterCascadeService cascadeService;
    private final StudentAccountService accountService;
    private final MemberMapper memberMapper;
    private final UserMapper userMapper;
    private final TeamService teamService;
    private final AttendanceRecordMapper recordMapper;

    public GraduationArchiveService(StudentRosterMapper rosterMapper,
                                    GraduatedArchiveMapper archiveMapper,
                                    RosterCascadeService cascadeService,
                                    StudentAccountService accountService,
                                    MemberMapper memberMapper,
                                    UserMapper userMapper,
                                    TeamService teamService,
                                    AttendanceRecordMapper recordMapper) {
        this.rosterMapper = rosterMapper;
        this.archiveMapper = archiveMapper;
        this.cascadeService = cascadeService;
        this.accountService = accountService;
        this.memberMapper = memberMapper;
        this.userMapper = userMapper;
        this.teamService = teamService;
        this.recordMapper = recordMapper;
    }

    /* ==================== 预览 ==================== */

    /** 解析名单并预览能匹配到哪些在册学生（不写库） */
    public Map<String, Object> preview(MultipartFile file, String semester) {
        RosterSheetParser.Result parsed = RosterSheetParser.parse(file);
        Map<String, StudentRoster> byNo = new HashMap<>();
        Map<String, StudentRoster> byName = new HashMap<>();
        Map<String, StudentRoster> byPhone = new HashMap<>();
        loadIndexes(semester, byNo, byName, byPhone);

        List<Map<String, Object>> samples = new ArrayList<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        int matched = 0;
        int already = 0;
        for (RosterSheetParser.ParsedRow row : parsed.rows) {
            StudentRoster hit = match(row, byNo, byName, byPhone);
            String status;
            if (hit == null) {
                status = "未找到花名册学生";
                errors.add(rowError(row, status));
            } else if (existsArchive(hit.getId())) {
                status = "已归档，跳过";
                already++;
            } else {
                status = "可清除";
                matched++;
            }
            if (samples.size() < 30) {
                Map<String, Object> sample = new LinkedHashMap<>();
                sample.put("row", row.rowNo);
                sample.put("realName", row.realName);
                sample.put("className", row.className);
                sample.put("studentNo", row.studentNo);
                sample.put("phone", row.phone);
                sample.put("status", status);
                if (hit != null) {
                    sample.put("rosterId", hit.getId());
                    sample.put("semester", hit.getSemester());
                    sample.put("className", hit.getClassName());
                }
                samples.add(sample);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", parsed.rows.size());
        data.put("matched", matched);
        data.put("already", already);
        data.put("unmatched", parsed.rows.size() - matched - already);
        data.put("semester", StringUtils.isNotEmpty(semester) ? semester : "全部年级");
        data.put("format", parsed.format);
        data.put("sheetName", parsed.sheetName);
        data.put("sheetCount", parsed.sheetCount);
        data.put("headerRowNo", parsed.headerRowNo);
        data.put("headerFound", parsed.headerFound);
        data.put("mapping", parsed.mapping);
        data.put("warnings", parsed.warnings);
        data.put("samples", samples);
        data.put("errors", errors);
        return data;
    }

    /* ==================== 执行清除 ==================== */

    /** 按上传的毕业名单批量清除并归档 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importAndArchive(MultipartFile file, String semester, String reason,
                                                Long operatorId, String operatorName) {
        RosterSheetParser.Result parsed = RosterSheetParser.parse(file);
        Map<String, StudentRoster> byNo = new HashMap<>();
        Map<String, StudentRoster> byName = new HashMap<>();
        Map<String, StudentRoster> byPhone = new HashMap<>();
        loadIndexes(semester, byNo, byName, byPhone);

        Set<Long> ids = new LinkedHashSet<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        int unmatched = 0;
        for (RosterSheetParser.ParsedRow row : parsed.rows) {
            StudentRoster hit = match(row, byNo, byName, byPhone);
            if (hit == null) {
                unmatched++;
                errors.add(rowError(row, "未找到花名册学生"));
                continue;
            }
            if (existsArchive(hit.getId())) {
                errors.add(rowError(row, "该学生已归档，跳过"));
                continue;
            }
            ids.add(hit.getId());
        }
        String finalReason = StringUtils.isNotEmpty(reason) ? reason.trim()
                : "毕业名单导入：" + (file.getOriginalFilename() == null ? "未命名文件" : file.getOriginalFilename());
        String batchId = newBatchId();
        Map<String, Object> stats = ids.isEmpty()
                ? new LinkedHashMap<>()
                : archiveStudents(ids, finalReason, operatorId, operatorName, batchId);
        stats.put("batchId", batchId);
        stats.put("total", parsed.rows.size());
        stats.put("unmatched", unmatched);
        stats.put("errors", errors);
        stats.put("warnings", parsed.warnings);
        stats.put("mapping", parsed.mapping);
        return stats;
    }

    /** 从花名册页面勾选后批量毕业归档 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> batchArchive(List<Long> rosterIds, String reason,
                                            Long operatorId, String operatorName) {
        Set<Long> ids = rosterIds == null ? new LinkedHashSet<>()
                : rosterIds.stream().filter(id -> id != null && id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", ids.size());
        stats.put("unmatched", 0);
        stats.put("errors", new ArrayList<Map<String, Object>>());
        if (ids.isEmpty()) {
            stats.put("archived", 0);
            return stats;
        }
        String finalReason = StringUtils.isNotEmpty(reason) ? reason.trim() : "手动批量清除";
        String batchId = newBatchId();
        stats.putAll(archiveStudents(ids, finalReason, operatorId, operatorName, batchId));
        stats.put("batchId", batchId);
        return stats;
    }

    /**
     * 真正执行归档 + 级联清除（唯一写库入口）
     */
    private Map<String, Object> archiveStudents(Set<Long> rosterIds, String reason,
                                                Long operatorId, String operatorName, String batchId) {
        List<Long> archivedIds = new ArrayList<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        for (Long rosterId : rosterIds) {
            StudentRoster roster = rosterMapper.selectById(rosterId);
            if (roster == null) {
                skipped.add(simpleError(rosterId, "花名册中找不到该学生"));
                continue;
            }
            if (existsArchive(rosterId)) {
                skipped.add(simpleError(rosterId, roster.getRealName() + " 已归档"));
                continue;
            }
            GraduatedArchive archive = buildArchive(roster, reason, operatorId, operatorName);
            archive.setBatchId(batchId);
            if (archiveMapper.insert(archive) <= 0) {
                skipped.add(simpleError(rosterId, "归档写入失败"));
                continue;
            }
            archivedIds.add(rosterId);
        }
        // 归档成功后才清花名册；同一个事务，任一步失败整体回滚，不会「清了却没归档」。
        // v1.12：毕业清除保留签到记录（留档），并清理空班级，让全站口径跟着花名册动态变化。
        Map<String, Object> cascade = cascadeService.deleteStudents(archivedIds, true);
        int classesCleared = archivedIds.isEmpty() ? 0 : cascadeService.clearEmptyClasses();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("archived", archivedIds.size());
        stats.put("skipped", skipped.size());
        stats.put("skippedDetail", skipped);
        stats.put("rosterDeleted", cascade.get("roster"));
        stats.put("accountsDeleted", cascade.get("accounts"));
        stats.put("membersDeleted", cascade.get("members"));
        stats.put("recordsKept", cascade.get("records"));
        stats.put("classesCleared", classesCleared);
        log.info("毕业归档完成 {} 人（批次 {}）：{}", archivedIds.size(), batchId, reason);
        return stats;
    }

    /** 生成归档批次号：可读时间戳 + 纳秒后缀，保证同一次操作同批、不同操作不同批 */
    private String newBatchId() {
        String ts = new java.text.SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        return "G" + ts + "-" + (System.nanoTime() % 100000);
    }

    private GraduatedArchive buildArchive(StudentRoster roster, String reason,
                                          Long operatorId, String operatorName) {
        GraduatedArchive archive = new GraduatedArchive();
        archive.setRosterId(roster.getId());
        archive.setSemester(roster.getSemester());
        archive.setClassName(roster.getClassName());
        archive.setStudentNo(roster.getStudentNo());
        archive.setRealName(roster.getRealName());
        archive.setGender(roster.getGender());
        archive.setPhone(roster.getPhone());
        archive.setIdCardHash(roster.getIdCardHash());
        archive.setOriginalStatus(roster.getStatus() == null ? 1 : roster.getStatus());
        archive.setReason(reason);
        archive.setArchivedAt(new Date());
        archive.setArchivedBy(operatorId);
        archive.setArchivedByName(operatorName);

        List<Long> userIds = studentUserIds(roster.getId());
        // v2.1.3 P1-03：记下原账号ID，恢复时把留档的签到记录重连到新账号
        archive.setOldUserId(userIds.isEmpty() ? null : userIds.get(0));
        List<String> teamIds = new ArrayList<>();
        List<String> teamRoles = new ArrayList<>();
        List<String> teamNames = new ArrayList<>();
        if (!userIds.isEmpty()) {
            QueryWrapper<Member> query = new QueryWrapper<>();
            query.lambda().in(Member::getUserId, userIds).eq(Member::getStatus, 1)
                    .orderByAsc(Member::getId);
            for (Member member : memberMapper.selectList(query)) {
                if (member.getTeamId() == null) {
                    continue;
                }
                teamIds.add(String.valueOf(member.getTeamId()));
                teamRoles.add(String.valueOf(member.getRole() == null ? 0 : member.getRole()));
                Team team = teamService.getById(member.getTeamId());
                teamNames.add(team == null ? ("社团 " + member.getTeamId()) : team.getName());
            }
        }
        archive.setTeamIds(String.join(",", teamIds));
        archive.setTeamRoles(String.join(",", teamRoles));
        archive.setTeamNames(String.join("、", teamNames));
        return archive;
    }

    /* ==================== 查询 / 导出 / 恢复 ==================== */

    public IPage<GraduatedArchive> list(int currentPage, int pageSize,
                                        String keyword, String semester, String className) {
        Page<GraduatedArchive> page = new Page<>(Math.max(1, currentPage), Math.max(1, Math.min(pageSize, 200)));
        QueryWrapper<GraduatedArchive> query = new QueryWrapper<>();
        query.lambda()
                .eq(StringUtils.isNotEmpty(semester), GraduatedArchive::getSemester, semester)
                .like(StringUtils.isNotEmpty(className), GraduatedArchive::getClassName, className)
                .orderByDesc(GraduatedArchive::getArchivedAt);
        if (StringUtils.isNotEmpty(keyword)) {
            String kw = keyword.trim();
            query.lambda().and(w -> w.like(GraduatedArchive::getRealName, kw)
                    .or().like(GraduatedArchive::getClassName, kw)
                    .or().like(GraduatedArchive::getStudentNo, kw)
                    .or().like(GraduatedArchive::getPhone, kw)
                    .or().like(GraduatedArchive::getTeamNames, kw));
        }
        return archiveMapper.selectPage(page, query);
    }

    public List<GraduatedArchive> allForExport(String keyword, String semester, String className) {
        return list(1, 200, keyword, semester, className).getRecords();
    }

    /**
     * 归档页年级下拉（v1.12.2）：在册花名册与已归档学生合并去重，导入 26 级/新归档年级都会自动出现。
     *
     * @return [{grade, rosterCount, archivedCount}]，按年级倒序
     */
    public List<Map<String, Object>> grades() {
        Map<String, long[]> byGrade = new LinkedHashMap<>();

        QueryWrapper<StudentRoster> rosterQuery = new QueryWrapper<>();
        rosterQuery.select("semester AS g", "COUNT(*) AS c")
                .eq("status", 1).isNotNull("semester").ne("semester", "").groupBy("semester");
        for (Map<String, Object> row : rosterMapper.selectMaps(rosterQuery)) {
            String grade = mapString(row, "g");
            if (grade != null) {
                byGrade.computeIfAbsent(grade, k -> new long[2])[0] = mapLong(row, "c");
            }
        }

        QueryWrapper<GraduatedArchive> archiveQuery = new QueryWrapper<>();
        archiveQuery.select("semester AS g", "COUNT(*) AS c")
                .isNotNull("semester").ne("semester", "").groupBy("semester");
        for (Map<String, Object> row : archiveMapper.selectMaps(archiveQuery)) {
            String grade = mapString(row, "g");
            if (grade != null) {
                byGrade.computeIfAbsent(grade, k -> new long[2])[1] = mapLong(row, "c");
            }
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : byGrade.entrySet()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("grade", entry.getKey());
            item.put("rosterCount", entry.getValue()[0]);
            item.put("archivedCount", entry.getValue()[1]);
            result.add(item);
        }
        result.sort((a, b) -> String.valueOf(b.get("grade")).compareTo(String.valueOf(a.get("grade"))));
        return result;
    }

    /** H2 会把别名转小写，MySQL 保留原样，忽略大小写取值 */
    private static String mapString(Map<String, Object> row, String key) {
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue() == null ? null : String.valueOf(entry.getValue()).trim();
            }
        }
        return null;
    }

    private static long mapLong(Map<String, Object> row, String key) {
        String value = mapString(row, key);
        if (value == null || value.isEmpty()) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** 从归档恢复：重建花名册行、学生账号与社团身份；归档记录随之删除 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> restore(Long archiveId) {
        GraduatedArchive archive = archiveId == null ? null : archiveMapper.selectById(archiveId);
        if (archive == null) {
            throw new IllegalArgumentException("归档记录不存在");
        }
        Map<String, Object> result = restoreArchive(archive);
        archiveMapper.deleteById(archiveId);
        return result;
    }

    /** 恢复单个归档的核心逻辑（不含删除归档记录，供单条/批量复用） */
    private Map<String, Object> restoreArchive(GraduatedArchive archive) {
        QueryWrapper<StudentRoster> dup = new QueryWrapper<>();
        dup.lambda().eq(StudentRoster::getSemester, archive.getSemester())
                .eq(StudentRoster::getClassName, archive.getClassName())
                .eq(StudentRoster::getRealName, archive.getRealName());
        if (rosterMapper.selectCount(dup) > 0) {
            throw new IllegalArgumentException("花名册中已有同名学生，不能重复恢复");
        }
        StudentRoster roster = new StudentRoster();
        roster.setSemester(archive.getSemester());
        roster.setClassName(archive.getClassName());
        roster.setStudentNo(archive.getStudentNo());
        roster.setRealName(archive.getRealName());
        roster.setGender(archive.getGender());
        roster.setPhone(archive.getPhone());
        roster.setIdCardHash(archive.getIdCardHash() == null || archive.getIdCardHash().isBlank()
                ? "pending" : archive.getIdCardHash());
        roster.setStatus(archive.getOriginalStatus() == null ? 1 : archive.getOriginalStatus());
        roster.setCreateTime(new Date());
        roster.setUpdateTime(new Date());
        if (rosterMapper.insert(roster) <= 0) {
            throw new IllegalStateException("恢复花名册失败");
        }
        User user = accountService.ensureAccount(roster);
        // v2.1.3 P1-03：归档时保留了签到记录但删除了旧账号；恢复后重连到新账号，避免历史考勤断链
        if (archive.getOldUserId() != null && user != null && user.getUserId() != null
                && !archive.getOldUserId().equals(user.getUserId())) {
            LambdaUpdateWrapper<AttendanceRecord> relink = new LambdaUpdateWrapper<>();
            relink.set(AttendanceRecord::getUserId, user.getUserId())
                    .eq(AttendanceRecord::getUserId, archive.getOldUserId());
            int relinked = recordMapper.update(null, relink);
            if (relinked > 0) {
                log.info("恢复归档 {} 时重连 {} 条历史签到记录（oldUserId={} -> userId={}）",
                        archive.getId(), relinked, archive.getOldUserId(), user.getUserId());
            }
        }
        int restoredMembers = 0;
        List<Long> teamIds = parseNumbers(archive.getTeamIds());
        List<Integer> roles = parseNumbers(archive.getTeamRoles()).stream()
                .map(n -> n.intValue()).collect(Collectors.toList());
        for (int i = 0; i < teamIds.size(); i++) {
            Long teamId = teamIds.get(i);
            if (teamService.getById(teamId) == null || user == null || user.getUserId() == null) {
                continue;
            }
            QueryWrapper<Member> exists = new QueryWrapper<>();
            exists.lambda().eq(Member::getTeamId, teamId).eq(Member::getUserId, user.getUserId())
                    .eq(Member::getStatus, 1);
            if (memberMapper.selectCount(exists) > 0) {
                continue;
            }
            Member member = new Member();
            member.setTeamId(teamId);
            member.setUserId(user.getUserId());
            member.setRole(i < roles.size() ? roles.get(i) : 0);
            member.setStatus(1);
            member.setJoinTime(new Date());
            if (memberMapper.insert(member) > 0) {
                restoredMembers++;
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("rosterId", roster.getId());
        result.put("realName", roster.getRealName());
        result.put("userId", user == null ? null : user.getUserId());
        result.put("restoredMembers", restoredMembers);
        return result;
    }

    /** 批次列表：按 batch_id 聚合，供归档页「按批次批量恢复」 */
    public List<Map<String, Object>> listBatches() {
        QueryWrapper<GraduatedArchive> query = new QueryWrapper<>();
        query.lambda().isNotNull(GraduatedArchive::getBatchId)
                .orderByDesc(GraduatedArchive::getArchivedAt);
        Map<String, List<GraduatedArchive>> byBatch = new LinkedHashMap<>();
        for (GraduatedArchive row : archiveMapper.selectList(query)) {
            byBatch.computeIfAbsent(row.getBatchId(), k -> new ArrayList<>()).add(row);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, List<GraduatedArchive>> entry : byBatch.entrySet()) {
            List<GraduatedArchive> rows = entry.getValue();
            GraduatedArchive first = rows.get(0);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("batchId", entry.getKey());
            item.put("count", rows.size());
            item.put("archivedAt", first.getArchivedAt());
            item.put("reason", first.getReason());
            item.put("archivedByName", first.getArchivedByName());
            result.add(item);
        }
        return result;
    }

    /** 按批次批量恢复：把该批次归档的学生全部恢复到花名册 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> restoreBatch(String batchId) {
        if (batchId == null || batchId.isBlank()) {
            throw new IllegalArgumentException("批次号不能为空");
        }
        QueryWrapper<GraduatedArchive> query = new QueryWrapper<>();
        query.lambda().eq(GraduatedArchive::getBatchId, batchId).orderByAsc(GraduatedArchive::getId);
        List<GraduatedArchive> rows = archiveMapper.selectList(query);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("该批次下没有归档记录");
        }
        int restored = 0;
        List<String> skipped = new ArrayList<>();
        for (GraduatedArchive archive : rows) {
            try {
                restoreArchive(archive);
                archiveMapper.deleteById(archive.getId());
                restored++;
            } catch (IllegalArgumentException e) {
                skipped.add(archive.getRealName() + "：" + e.getMessage());
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("batchId", batchId);
        result.put("restored", restored);
        result.put("skipped", skipped);
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean purge(Long archiveId) {
        return archiveId != null && archiveMapper.deleteById(archiveId) > 0;
    }

    /* ==================== 内部工具 ==================== */

    private boolean existsArchive(Long rosterId) {
        if (rosterId == null) {
            return false;
        }
        QueryWrapper<GraduatedArchive> query = new QueryWrapper<>();
        query.lambda().eq(GraduatedArchive::getRosterId, rosterId).last("LIMIT 1");
        return archiveMapper.selectCount(query) > 0;
    }

    private void loadIndexes(String semester, Map<String, StudentRoster> byNo,
                             Map<String, StudentRoster> byName, Map<String, StudentRoster> byPhone) {
        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        if (StringUtils.isNotEmpty(semester)) {
            query.lambda().eq(StudentRoster::getSemester, semester.trim());
        }
        for (StudentRoster roster : rosterMapper.selectList(query)) {
            if (StringUtils.isNotEmpty(roster.getStudentNo())) {
                byNo.putIfAbsent(key(roster.getSemester(), roster.getStudentNo()), roster);
            }
            if (StringUtils.isNotEmpty(roster.getClassName()) && StringUtils.isNotEmpty(roster.getRealName())) {
                byName.putIfAbsent(key(roster.getSemester(), roster.getClassName() + "|" + roster.getRealName()), roster);
            }
            if (StringUtils.isNotEmpty(roster.getPhone())) {
                byPhone.putIfAbsent(key(roster.getSemester(), roster.getPhone()), roster);
            }
        }
    }

    private StudentRoster match(RosterSheetParser.ParsedRow row,
                                Map<String, StudentRoster> byNo,
                                Map<String, StudentRoster> byName,
                                Map<String, StudentRoster> byPhone) {
        // 先按学号全局找（名单里的学期可能和花名册不一致），找不到再按姓名/手机号找
        for (StudentRoster roster : byNo.values()) {
            if (StringUtils.isNotEmpty(row.studentNo)
                    && row.studentNo.trim().equalsIgnoreCase(trim(roster.getStudentNo()))) {
                return roster;
            }
        }
        for (StudentRoster roster : byName.values()) {
            if (StringUtils.isNotEmpty(row.className) && StringUtils.isNotEmpty(row.realName)
                    && row.className.trim().equals(trim(roster.getClassName()))
                    && row.realName.trim().equals(trim(roster.getRealName()))) {
                return roster;
            }
        }
        for (StudentRoster roster : byPhone.values()) {
            if (StringUtils.isNotEmpty(row.phone) && row.phone.trim().equals(trim(roster.getPhone()))) {
                return roster;
            }
        }
        return null;
    }

    private String key(String a, String b) {
        return trim(a) + "|" + trim(b);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private List<Long> studentUserIds(Long rosterId) {
        List<Long> ids = new ArrayList<>();
        if (rosterId == null) {
            return ids;
        }
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getUsername, "stu_" + rosterId)
                .or().eq(User::getRosterId, rosterId);
        for (User user : userMapper.selectList(query)) {
            if (user.getUserId() != null) {
                ids.add(user.getUserId());
            }
        }
        return ids;
    }

    private Map<String, Object> rowError(RosterSheetParser.ParsedRow row, String reason) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("row", row.rowNo);
        error.put("realName", row.realName);
        error.put("className", row.className);
        error.put("studentNo", row.studentNo);
        error.put("reason", reason);
        return error;
    }

    private Map<String, Object> simpleError(Long rosterId, String reason) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("rosterId", rosterId);
        error.put("reason", reason);
        return error;
    }

    private List<Long> parseNumbers(String text) {
        if (text == null || text.isBlank()) {
            return new ArrayList<>();
        }
        List<Long> result = new ArrayList<>();
        for (String part : Arrays.asList(text.split(","))) {
            try {
                result.add(Long.valueOf(part.trim()));
            } catch (NumberFormatException ignored) {
                // 忽略脏数据，不让一条坏记录影响其他社团恢复
            }
        }
        return result;
    }
}
