package fun.wsss.web.team.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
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
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.entity.TeamArchive;
import fun.wsss.web.team.mapper.TeamArchiveMapper;
import fun.wsss.web.teamapply.entity.TeamApply;
import fun.wsss.web.teamapply.mapper.TeamApplyMapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 社团归档与找回服务（v1.8 新增）
 *
 * <p><b>为什么要归档</b>：v1.7 之前删社团是物理删除 + 级联清空成员/考勤/报表，
 * 删错了就再也找不回来。v1.8 起删除前先把整棵依赖数据打包成 JSON 快照存进
 * {@code team_archive}，管理员可以在「已删除社团」列表里原样恢复。
 *
 * <p><b>快照内容</b>：member / attendance_session / attendance_record /
 * leave_request / attendance_report / attendance_report_item 六张表。
 * news 与 team_apply 的 team_id 可空，删除时只解除归属、不进快照。
 *
 * <p><b>恢复策略</b>：社团与所有历史记录都用新的自增 ID 重建，
 * 因此必须维护 session_id / report_id 的新旧映射，否则签到记录会挂错场次。
 * 签到码有唯一约束，恢复时若撞号就重新生成；场次一律恢复为「已结束」。
 *
 * @author backend-dev（v1.8）
 */
@Service
public class TeamArchiveService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final TeamArchiveMapper teamArchiveMapper;
    private final TeamService teamService;
    private final MemberMapper memberMapper;
    private final NewsMapper newsMapper;
    private final TeamApplyMapper teamApplyMapper;
    private final AttendanceSessionMapper attendanceSessionMapper;
    private final AttendanceRecordMapper attendanceRecordMapper;
    private final LeaveRequestMapper leaveRequestMapper;
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final UserService userService;
    private final ObjectMapper objectMapper;

    public TeamArchiveService(TeamArchiveMapper teamArchiveMapper,
                               TeamService teamService,
                               MemberMapper memberMapper,
                               NewsMapper newsMapper,
                               TeamApplyMapper teamApplyMapper,
                               AttendanceSessionMapper attendanceSessionMapper,
                               AttendanceRecordMapper attendanceRecordMapper,
                               LeaveRequestMapper leaveRequestMapper,
                               AttendanceReportMapper reportMapper,
                               AttendanceReportItemMapper reportItemMapper,
                               UserService userService,
                               ObjectMapper objectMapper) {
        this.teamArchiveMapper = teamArchiveMapper;
        this.teamService = teamService;
        this.memberMapper = memberMapper;
        this.newsMapper = newsMapper;
        this.teamApplyMapper = teamApplyMapper;
        this.attendanceSessionMapper = attendanceSessionMapper;
        this.attendanceRecordMapper = attendanceRecordMapper;
        this.leaveRequestMapper = leaveRequestMapper;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.userService = userService;
        this.objectMapper = objectMapper;
    }

    /**
     * 归档快照：把社团的全部依赖数据打包成 JSON
     */
    public Map<String, Object> buildSnapshot(Long teamId) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("members", memberMapper.selectList(new QueryWrapper<Member>()
                .lambda().eq(Member::getTeamId, teamId)));
        snapshot.put("sessions", attendanceSessionMapper.selectList(new QueryWrapper<AttendanceSession>()
                .lambda().eq(AttendanceSession::getTeamId, teamId)));
        snapshot.put("records", recordsOfTeam(teamId));
        snapshot.put("leaves", leaveRequestMapper.selectList(new QueryWrapper<LeaveRequest>()
                .lambda().eq(LeaveRequest::getTeamId, teamId)));
        snapshot.put("reports", reportMapper.selectList(new QueryWrapper<AttendanceReport>()
                .lambda().eq(AttendanceReport::getTeamId, teamId)));
        snapshot.put("reportItems", reportItemsOfTeam(teamId));
        return snapshot;
    }

    /**
     * 删除社团：先归档快照，再级联清理依赖数据
     *
     * @return 归档 ID 与各表处理条数
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> archiveAndPurge(Long teamId, Long operatorId) {
        Team team = teamService.getById(teamId);
        if (team == null) {
            throw new IllegalArgumentException("社团不存在");
        }
        String operatorName = null;
        if (operatorId != null) {
            User operator = userService.getById(operatorId);
            operatorName = operator == null ? null : operator.getNickname();
        }

        TeamArchive archive = new TeamArchive();
        archive.setTeamId(team.getId());
        archive.setTeamName(team.getName());
        archive.setCategoryId(team.getCategoryId());
        archive.setImage(team.getImage());
        archive.setDetails(team.getDetails());
        archive.setCreateTime(team.getCreateTime());
        archive.setHasTop(team.getHasTop());
        archive.setLeader(team.getLeader());
        archive.setLocation(team.getLocation());
        archive.setFoundDate(team.getFoundDate());
        archive.setSnapshotJson(writeJson(buildSnapshot(teamId)));
        archive.setDeletedAt(new Date());
        archive.setDeletedBy(operatorId);
        archive.setDeletedByName(operatorName);
        archive.setStatus(0);
        teamArchiveMapper.insert(archive);

        Map<String, Object> counts = purgeTeamDependencies(teamId);
        counts.put("archiveId", archive.getId());
        if (teamService.removeById(teamId)) {
            counts.put("teamName", team.getName());
        }
        return counts;
    }

    /**
     * 恢复前的可恢复性检查（在事务外做，避免异常把事务标记成 rollback-only）
     *
     * @param archiveId 归档记录ID
     * @throws IllegalArgumentException 不满足恢复条件时抛出，message 为可直接展示给用户的提示
     */
    public void checkRestorable(Long archiveId) {
        TeamArchive archive = teamArchiveMapper.selectById(archiveId);
        if (archive == null) {
            throw new IllegalArgumentException("归档记录不存在");
        }
        if (archive.getStatus() != null && archive.getStatus() == 1) {
            throw new IllegalArgumentException("该社团已恢复过，不能重复恢复");
        }
        if (teamService.getById(archive.getTeamId()) != null) {
            throw new IllegalArgumentException("原社团 ID 已被占用，请先处理同名社团");
        }
        QueryWrapper<Team> sameName = new QueryWrapper<>();
        sameName.lambda().eq(Team::getName, archive.getTeamName());
        if (teamService.count(sameName) > 0) {
            throw new IllegalArgumentException("已存在同名社团「" + archive.getTeamName() + "」，请先改名");
        }
    }

    /**
     * 恢复已删除社团：社团本体与全部历史数据按新 ID 重建
     *
     * <p>调用前应先走 {@link #checkRestorable} 做校验：
     * 本方法带事务，若在事务内抛业务异常再 catch，事务已被标记 rollback-only，
     * 提交时会抛 UnexpectedRollbackException，把真实提示盖成「服务器内部错误」。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> restore(Long archiveId) {
        TeamArchive archive = teamArchiveMapper.selectById(archiveId);
        if (archive == null) {
            throw new IllegalArgumentException("归档记录不存在");
        }
        if (archive.getStatus() != null && archive.getStatus() == 1) {
            throw new IllegalArgumentException("该社团已恢复过，不能重复恢复");
        }
        Team existing = teamService.getById(archive.getTeamId());
        if (existing != null) {
            throw new IllegalArgumentException("原社团 ID 已被占用，请先处理同名社团");
        }

        // 同名检查：恢复出来的社团不能与现存社团重名
        QueryWrapper<Team> sameName = new QueryWrapper<>();
        sameName.lambda().eq(Team::getName, archive.getTeamName());
        if (teamService.count(sameName) > 0) {
            throw new IllegalArgumentException("已存在同名社团「" + archive.getTeamName() + "」，请先改名");
        }

        Map<String, Object> snapshot = readSnapshot(archive.getSnapshotJson());

        // 1) 重建社团本体
        Team team = new Team();
        team.setCategoryId(archive.getCategoryId());
        team.setName(archive.getTeamName());
        team.setImage(archive.getImage());
        team.setDetails(archive.getDetails());
        team.setCreateTime(archive.getCreateTime() == null ? new Date() : archive.getCreateTime());
        team.setHasTop(archive.getHasTop() == null ? "0" : archive.getHasTop());
        team.setLeader(archive.getLeader());
        team.setLocation(archive.getLocation());
        team.setFoundDate(archive.getFoundDate());
        teamService.save(team);
        Long newTeamId = team.getId();

        int members = 0;
        int sessions = 0;
        int records = 0;
        int leaves = 0;
        int reports = 0;
        int reportItems = 0;

        // 2) 重建成员
        for (Member old : listOf(snapshot, "members", Member.class)) {
            Member member = new Member();
            member.setTeamId(newTeamId);
            member.setUserId(old.getUserId());
            member.setRole(old.getRole());
            member.setStatus(old.getStatus());
            member.setJoinTime(old.getJoinTime());
            if (memberMapper.insert(member) > 0) {
                members++;
            }
        }

        // 3) 重建考勤场次 + 签到记录（session_id 要改写成新 ID）
        Map<Long, Long> sessionIdMap = new HashMap<>();
        for (AttendanceSession old : listOf(snapshot, "sessions", AttendanceSession.class)) {
            AttendanceSession session = new AttendanceSession();
            session.setTeamId(newTeamId);
            session.setTitle(old.getTitle());
            session.setCreatorId(old.getCreatorId());
            session.setStartTime(old.getStartTime());
            session.setEndTime(old.getEndTime());
            session.setLateMinutes(old.getLateMinutes());
            session.setCode(uniqueSessionCode(old.getCode()));
            session.setQrToken(null);
            // 历史场次恢复后一律视为已结束，避免旧二维码还能签到
            session.setStatus(0);
            session.setCreateTime(old.getCreateTime());
            attendanceSessionMapper.insert(session);
            sessionIdMap.put(old.getId(), session.getId());
            sessions++;
        }
        for (AttendanceRecord old : listOf(snapshot, "records", AttendanceRecord.class)) {
            Long newSessionId = sessionIdMap.get(old.getSessionId());
            if (newSessionId == null) {
                continue;
            }
            AttendanceRecord record = new AttendanceRecord();
            record.setSessionId(newSessionId);
            record.setUserId(old.getUserId());
            record.setStatus(old.getStatus());
            record.setMethod(old.getMethod());
            record.setCheckinTime(old.getCheckinTime());
            record.setCreateTime(old.getCreateTime());
            if (attendanceRecordMapper.insert(record) > 0) {
                records++;
            }
        }

        // 4) 重建请假
        for (LeaveRequest old : listOf(snapshot, "leaves", LeaveRequest.class)) {
            LeaveRequest leave = new LeaveRequest();
            leave.setUserId(old.getUserId());
            leave.setTeamId(newTeamId);
            leave.setStartTime(old.getStartTime());
            leave.setEndTime(old.getEndTime());
            leave.setReason(old.getReason());
            leave.setStatus(old.getStatus());
            leave.setReviewerId(old.getReviewerId());
            leave.setComment(old.getComment());
            leave.setCreateTime(old.getCreateTime());
            if (leaveRequestMapper.insert(leave) > 0) {
                leaves++;
            }
        }

        // 5) 重建报表 + 明细（report_id 要改写成新 ID）
        Map<Long, Long> reportIdMap = new HashMap<>();
        for (AttendanceReport old : listOf(snapshot, "reports", AttendanceReport.class)) {
            AttendanceReport report = new AttendanceReport();
            report.setTeamId(newTeamId);
            report.setPeriodStart(old.getPeriodStart());
            report.setPeriodEnd(old.getPeriodEnd());
            report.setPeriodType(old.getPeriodType());
            report.setSummaryJson(old.getSummaryJson());
            report.setCreateTime(old.getCreateTime());
            reportMapper.insert(report);
            reportIdMap.put(old.getId(), report.getId());
            reports++;
        }
        for (AttendanceReportItem old : listOf(snapshot, "reportItems", AttendanceReportItem.class)) {
            Long newReportId = reportIdMap.get(old.getReportId());
            if (newReportId == null) {
                continue;
            }
            AttendanceReportItem item = new AttendanceReportItem();
            item.setReportId(newReportId);
            item.setUserId(old.getUserId());
            item.setNickName(old.getNickName());
            item.setClassName(old.getClassName());
            item.setPhone(old.getPhone());
            item.setShouldAttend(old.getShouldAttend());
            item.setAttended(old.getAttended());
            item.setAbsent(old.getAbsent());
            item.setLate(old.getLate());
            item.setLeave(old.getLeave());
            item.setRate(old.getRate());
            if (reportItemMapper.insert(item) > 0) {
                reportItems++;
            }
        }

        archive.setStatus(1);
        archive.setRestoredAt(new Date());
        teamArchiveMapper.updateById(archive);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("teamId", newTeamId);
        result.put("teamName", team.getName());
        result.put("restoredMembers", members);
        result.put("restoredSessions", sessions);
        result.put("restoredRecords", records);
        result.put("restoredLeaves", leaves);
        result.put("restoredReports", reports);
        result.put("restoredReportItems", reportItems);
        return result;
    }

    /**
     * 彻底清除归档（不再找回）
     */
    public boolean purgeArchive(Long archiveId) {
        return teamArchiveMapper.deleteById(archiveId) > 0;
    }

    /**
     * 删除社团前清理所有依赖它的业务数据，避免留下悬挂 team_id
     *
     * <p>attendance_session / leave_request / attendance_report 的 team_id 是 NOT NULL，
     * 不能置空，只能随社团一起删除（含明细）；team_apply 与 news 保留历史，仅解除归属。
     *
     * @param teamId 社团ID
     * @return 各表处理条数
     */
    public Map<String, Object> purgeTeamDependencies(Long teamId) {
        Map<String, Object> counts = new LinkedHashMap<>();
        int members = memberMapper.delete(new QueryWrapper<Member>().lambda().eq(Member::getTeamId, teamId));
        counts.put("removedMembers", members);

        UpdateWrapper<News> newsUpdate = new UpdateWrapper<>();
        newsUpdate.lambda().eq(News::getTeamId, teamId).set(News::getTeamId, null);
        counts.put("detachedNews", newsMapper.update(null, newsUpdate));

        UpdateWrapper<TeamApply> applyUpdate = new UpdateWrapper<>();
        applyUpdate.lambda().eq(TeamApply::getTeamId, teamId).set(TeamApply::getTeamId, null);
        counts.put("detachedApplies", teamApplyMapper.update(null, applyUpdate));

        QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
        recordQuery.inSql("session_id", "SELECT id FROM attendance_session WHERE team_id = " + teamId);
        counts.put("removedAttendanceRecords", attendanceRecordMapper.delete(recordQuery));
        counts.put("removedSessions",
                attendanceSessionMapper.delete(new QueryWrapper<AttendanceSession>().lambda()
                        .eq(AttendanceSession::getTeamId, teamId)));

        counts.put("removedLeaves", leaveRequestMapper.delete(new QueryWrapper<LeaveRequest>().lambda()
                .eq(LeaveRequest::getTeamId, teamId)));

        QueryWrapper<AttendanceReportItem> itemQuery = new QueryWrapper<>();
        itemQuery.inSql("report_id", "SELECT id FROM attendance_report WHERE team_id = " + teamId);
        counts.put("removedReportItems", reportItemMapper.delete(itemQuery));
        counts.put("removedReports", reportMapper.delete(new QueryWrapper<AttendanceReport>().lambda()
                .eq(AttendanceReport::getTeamId, teamId)));
        return counts;
    }

    /* ---------------- 内部工具 ---------------- */

    private List<AttendanceRecord> recordsOfTeam(Long teamId) {
        return attendanceRecordMapper.selectList(new QueryWrapper<AttendanceRecord>()
                .lambda().inSql(AttendanceRecord::getSessionId,
                        "SELECT id FROM attendance_session WHERE team_id = " + teamId));
    }

    private List<AttendanceReportItem> reportItemsOfTeam(Long teamId) {
        return reportItemMapper.selectList(new QueryWrapper<AttendanceReportItem>()
                .lambda().inSql(AttendanceReportItem::getReportId,
                        "SELECT id FROM attendance_report WHERE team_id = " + teamId));
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("归档快照序列化失败", e);
        }
    }

    private Map<String, Object> readSnapshot(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException("归档快照解析失败", e);
        }
    }

    private <T> List<T> listOf(Map<String, Object> snapshot, String key, Class<T> type) {
        Object raw = snapshot.get(key);
        List<T> result = new ArrayList<>();
        if (!(raw instanceof List)) {
            return result;
        }
        try {
            String json = objectMapper.writeValueAsString(raw);
            List<T> parsed = objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, type));
            result.addAll(parsed);
        } catch (Exception e) {
            throw new IllegalStateException("归档快照字段 " + key + " 解析失败", e);
        }
        return result;
    }

    /**
     * 签到码在库里唯一；恢复历史场次时若撞号就换一个
     */
    private String uniqueSessionCode(String oldCode) {
        String base = oldCode;
        if (base == null || base.isBlank()) {
            base = String.format("%06d", RANDOM.nextInt(1_000_000));
        }
        String candidate = base;
        for (int i = 0; i < 10; i++) {
            QueryWrapper<AttendanceSession> query = new QueryWrapper<>();
            query.lambda().eq(AttendanceSession::getCode, candidate);
            if (attendanceSessionMapper.selectCount(query) == 0) {
                return candidate;
            }
            candidate = String.format("%06d", RANDOM.nextInt(1_000_000));
        }
        return candidate;
    }
}
