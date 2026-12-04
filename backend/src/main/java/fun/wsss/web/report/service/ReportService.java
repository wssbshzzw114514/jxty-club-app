package fun.wsss.web.report.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import fun.wsss.web.attendance.entity.AttendanceSession;
import fun.wsss.web.attendance.mapper.AttendanceRecordMapper;
import fun.wsss.web.attendance.mapper.AttendanceSessionMapper;
import fun.wsss.web.leave.entity.LeaveRequest;
import fun.wsss.web.leave.mapper.LeaveRequestMapper;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.report.entity.AttendanceReport;
import fun.wsss.web.report.entity.AttendanceReportItem;
import fun.wsss.web.report.mapper.AttendanceReportItemMapper;
import fun.wsss.web.report.mapper.AttendanceReportMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 考勤报表服务
 *
 * <p>统计口径：对每个社团、每个成员统计周期内
 * 应到（加入期间 status=1，join_time 不晚于场次开始的场次数）、
 * 实到/迟到（按 attendance_record status，1 出勤 / 2 迟到）、
 * 缺勤（无签到记录且无通过的请假）、
 * 请假（leave_request 通过且与场次时间重叠）。
 * 同社团同周期重复生成时先删旧快照。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Service
public class ReportService {

    private final AttendanceSessionMapper sessionMapper;
    private final AttendanceRecordMapper recordMapper;
    private final LeaveRequestMapper leaveRequestMapper;
    private final MemberService memberService;
    private final UserService userService;
    private final StudentRosterMapper studentRosterMapper;
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final fun.wsss.web.team.service.TeamService teamService;

    public ReportService(AttendanceSessionMapper sessionMapper,
                         AttendanceRecordMapper recordMapper,
                         LeaveRequestMapper leaveRequestMapper,
                         MemberService memberService,
                         UserService userService,
                         StudentRosterMapper studentRosterMapper,
                         AttendanceReportMapper reportMapper,
                         AttendanceReportItemMapper reportItemMapper,
                         fun.wsss.web.team.service.TeamService teamService) {
        this.sessionMapper = sessionMapper;
        this.recordMapper = recordMapper;
        this.leaveRequestMapper = leaveRequestMapper;
        this.memberService = memberService;
        this.userService = userService;
        this.studentRosterMapper = studentRosterMapper;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.teamService = teamService;
    }

    /**
     * 为时间范围内的全部社团生成报表快照
     *
     * @param from       周期开始（含）
     * @param to         周期结束（含）
     * @param periodType 周期类型（daily/weekly/monthly/custom）
     * @return 生成结果 {generated, teams:[{teamId, sessions, members}]}
     */
    public Map<String, Object> generate(Date from, Date to, String periodType) {
        return generate(from, to, periodType, null);
    }

    /**
     * 为时间范围内的社团生成报表快照（可限定单个社团，v1.6 手动生成用）
     *
     * @param from       周期开始（含）
     * @param to         周期结束（含）
     * @param periodType 周期类型（daily/weekly/monthly/custom）
     * @param onlyTeamId 只生成该社团（null 表示全部社团）
     * @return 生成结果 {generated, skipped, teams:[{teamId, sessions, members}]}
     */
    public Map<String, Object> generate(Date from, Date to, String periodType, Long onlyTeamId) {
        List<Long> teamIds;
        if (onlyTeamId != null) {
            teamIds = List.of(onlyTeamId);
        } else {
            // 找出周期内有场次的社团
            QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
            sessionQuery.select("DISTINCT team_id")
                    .ge("start_time", from)
                    .le("start_time", to);
            teamIds = sessionMapper.selectObjs(sessionQuery).stream()
                    .map(obj -> ((Number) obj).longValue())
                    .collect(Collectors.toList());
        }

        List<Map<String, Object>> teams = new ArrayList<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        for (Long teamId : teamIds) {
            Map<String, Object> item = generateTeam(teamId, from, to, periodType);
            if (item == null) {
                Map<String, Object> empty = new LinkedHashMap<>();
                empty.put("teamId", teamId);
                empty.put("reason", "周期内没有考勤场次");
                skipped.add(empty);
            } else {
                teams.add(item);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generated", teams.size());
        result.put("teams", teams);
        result.put("skipped", skipped);
        return result;
    }

    /**
     * 手动调取数据（预览，不落库）
     *
     * <p>按选定时间段统计每个社团的场次、成员、应到/实到/迟到/缺勤/请假，
     * 供后台在生成报表前先核对数据；口径与正式生成完全一致。
     *
     * @param from     周期开始（含）
     * @param to       周期结束（含）
     * @param onlyTeam 只统计该社团（null 表示全部社团）
     * @return 每个社团一行的统计
     */
    public List<Map<String, Object>> preview(Date from, Date to, Long onlyTeam) {
        List<Long> teamIds;
        if (onlyTeam != null) {
            teamIds = List.of(onlyTeam);
        } else {
            QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
            sessionQuery.select("DISTINCT team_id")
                    .ge("start_time", from)
                    .le("start_time", to);
            teamIds = sessionMapper.selectObjs(sessionQuery).stream()
                    .map(obj -> ((Number) obj).longValue())
                    .collect(Collectors.toList());
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Long teamId : teamIds) {
            Map<String, Object> row = summarize(teamId, from, to);
            if (row != null) {
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * 单社团统计（不落库）
     *
     * @return {teamId, teamName, sessions, members, shouldAttend, attended, late, absent, leave, rate}
     */
    public Map<String, Object> summarize(Long teamId, Date from, Date to) {
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);

        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);

        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, List<AttendanceRecord>> recordsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
            recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
            recordsBySession = recordMapper.selectList(recordQuery).stream()
                    .collect(Collectors.groupingBy(AttendanceRecord::getSessionId));
        }

        int should = 0;
        int attended = 0;
        int late = 0;
        int absent = 0;
        int leave = 0;
        for (AttendanceSession session : sessions) {
            Map<Long, AttendanceRecord> byUser = recordsBySession.getOrDefault(session.getId(), List.of())
                    .stream().collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));
            for (Member member : members) {
                if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                should++;
                AttendanceRecord record = byUser.get(member.getUserId());
                if (record != null) {
                    // v1.8：手动标的状态 3 是「请假」，不能计入出勤
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        leave++;
                        continue;
                    }
                    attended++;
                    if (recordStatus != null && recordStatus == 2) {
                        late++;
                    }
                } else if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    leave++;
                } else {
                    absent++;
                }
            }
        }

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("teamId", teamId);
        row.put("teamName", teamName(teamId));
        row.put("sessions", sessions.size());
        row.put("members", members.size());
        row.put("shouldAttend", should);
        row.put("attended", attended);
        row.put("late", late);
        row.put("absent", absent);
        row.put("leave", leave);
        row.put("rate", should == 0 ? 0.0
                : BigDecimal.valueOf(attended * 100.0 / should).setScale(1, RoundingMode.HALF_UP).doubleValue());
        return row;
    }

    /**
     * 社团名称（v1.8：报表里显示社团名而不只是 ID）
     */
    private String teamName(Long teamId) {
        if (teamId == null) {
            return null;
        }
        return teamNameCache.computeIfAbsent(teamId, id -> {
            fun.wsss.web.team.entity.Team team = teamService.getById(id);
            return team == null ? ("社团 " + id) : team.getName();
        });
    }

    /** 社团名缓存（一次请求内复用，避免逐行查库） */
    private final Map<Long, String> teamNameCache = new HashMap<>();

    /**
     * 逐人明细（v1.8）：精确到人名的考勤情况
     *
     * @param teamId   社团ID
     * @param from     周期开始
     * @param to       周期结束
     * @return 每成员一行 {userId, nickName, className, phone, shouldAttend, attended, absent, late, leave, rate}
     */
    public List<Map<String, Object>> memberDetails(Long teamId, Date from, Date to) {
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to)
                .orderByAsc(AttendanceSession::getStartTime);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);

        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);

        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, List<AttendanceRecord>> recordsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
            recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
            recordsBySession = recordMapper.selectList(recordQuery).stream()
                    .collect(Collectors.groupingBy(AttendanceRecord::getSessionId));
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        Map<Long, String> names = new HashMap<>();
        for (Member member : members) {
            int should = 0;
            int attended = 0;
            int absent = 0;
            int late = 0;
            int leave = 0;
            for (AttendanceSession session : sessions) {
                if (member.getJoinTime() != null && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                should++;
                Map<Long, AttendanceRecord> byUser = recordsBySession.getOrDefault(session.getId(), List.of())
                        .stream().collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));
                AttendanceRecord record = byUser.get(member.getUserId());
                if (record != null) {
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        leave++;
                        continue;
                    }
                    attended++;
                    if (recordStatus != null && recordStatus == 2) {
                        late++;
                    }
                } else if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    leave++;
                } else {
                    absent++;
                }
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", member.getUserId());
            row.put("nickName", resolveNickName(member.getUserId(), names));
            String[] identity = resolveIdentity(member.getUserId());
            row.put("className", identity[0]);
            row.put("phone", identity[1]);
            row.put("role", member.getRole());
            row.put("shouldAttend", should);
            row.put("attended", attended);
            row.put("absent", absent);
            row.put("late", late);
            row.put("leave", leave);
            row.put("rate", should == 0 ? 0.0
                    : BigDecimal.valueOf(attended * 100.0 / should).setScale(1, RoundingMode.HALF_UP).doubleValue());
            rows.add(row);
        }
        return rows;
    }

    private Map<String, Object> generateTeam(Long teamId, Date from, Date to, String periodType) {
        // 周期内没有任何场次时不生成空报表（手动指定社团时尤为常见）
        QueryWrapper<AttendanceSession> existQuery = new QueryWrapper<>();
        existQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to);
        if (sessionMapper.selectCount(existQuery) == 0) {
            return null;
        }

        // 先删旧快照（同社团同周期）
        QueryWrapper<AttendanceReport> old = new QueryWrapper<>();
        old.lambda()
                .eq(AttendanceReport::getTeamId, teamId)
                .eq(AttendanceReport::getPeriodStart, from)
                .eq(AttendanceReport::getPeriodEnd, to);
        List<AttendanceReport> oldReports = reportMapper.selectList(old);
        for (AttendanceReport oldReport : oldReports) {
            QueryWrapper<AttendanceReportItem> itemDelete = new QueryWrapper<>();
            itemDelete.lambda().eq(AttendanceReportItem::getReportId, oldReport.getId());
            reportItemMapper.delete(itemDelete);
            reportMapper.deleteById(oldReport.getId());
        }

        // 周期内场次
        QueryWrapper<AttendanceSession> sessionQuery = new QueryWrapper<>();
        sessionQuery.lambda()
                .eq(AttendanceSession::getTeamId, teamId)
                .ge(AttendanceSession::getStartTime, from)
                .le(AttendanceSession::getStartTime, to)
                .orderByAsc(AttendanceSession::getStartTime);
        List<AttendanceSession> sessions = sessionMapper.selectList(sessionQuery);

        // 在册成员（join_time 不晚于场次开始才算应到）
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, teamId).eq(Member::getStatus, 1);
        List<Member> members = memberService.list(memberQuery);

        // 周期内通过的请假（时间与场次重叠判断在循环里做）
        QueryWrapper<LeaveRequest> leaveQuery = new QueryWrapper<>();
        leaveQuery.lambda()
                .eq(LeaveRequest::getTeamId, teamId)
                .eq(LeaveRequest::getStatus, 1)
                .lt(LeaveRequest::getStartTime, to)
                .gt(LeaveRequest::getEndTime, from);
        List<LeaveRequest> leaves = leaveRequestMapper.selectList(leaveQuery);

        // 周期内签到记录
        List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).collect(Collectors.toList());
        Map<Long, List<AttendanceRecord>> recordsBySession = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            QueryWrapper<AttendanceRecord> recordQuery = new QueryWrapper<>();
            recordQuery.lambda().in(AttendanceRecord::getSessionId, sessionIds);
            recordsBySession = recordMapper.selectList(recordQuery).stream()
                    .collect(Collectors.groupingBy(AttendanceRecord::getSessionId));
        }

        // 每个成员累计
        Map<Long, int[]> stats = new LinkedHashMap<>();
        Map<Long, String> names = new HashMap<>();
        for (Member member : members) {
            stats.put(member.getUserId(), new int[5]); // should, attended, absent, late, leave
        }

        for (AttendanceSession session : sessions) {
            Map<Long, AttendanceRecord> byUser = recordsBySession.getOrDefault(session.getId(), List.of())
                    .stream().collect(Collectors.toMap(AttendanceRecord::getUserId, r -> r, (a, b) -> a));
            for (Member member : members) {
                // 加入期间：join_time 不晚于场次开始
                if (member.getJoinTime() != null
                        && member.getJoinTime().after(session.getStartTime())) {
                    continue;
                }
                int[] counter = stats.get(member.getUserId());
                counter[0]++;
                AttendanceRecord record = byUser.get(member.getUserId());
                if (record != null) {
                    // v1.8：手动标的状态 3 是「请假」，不能计入出勤
                    Integer recordStatus = record.getStatus();
                    if (recordStatus != null && recordStatus == 3) {
                        counter[4]++;
                        continue;
                    }
                    counter[1]++;
                    if (recordStatus != null && recordStatus == 2) {
                        counter[3]++;
                    }
                } else if (hasOverlappingLeave(leaves, member.getUserId(), session)) {
                    counter[4]++;
                } else {
                    counter[2]++;
                }
            }
        }

        // 写快照
        AttendanceReport report = new AttendanceReport();
        report.setTeamId(teamId);
        report.setPeriodStart(from);
        report.setPeriodEnd(to);
        report.setPeriodType(periodType);
        report.setCreateTime(new Date());

        int totalShould = 0;
        int totalAttended = 0;
        for (int[] counter : stats.values()) {
            totalShould += counter[0];
            totalAttended += counter[1];
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("sessions", sessions.size());
        summary.put("members", stats.size());
        summary.put("shouldAttend", totalShould);
        summary.put("attended", totalAttended);
        report.setSummaryJson(summary.toString());
        reportMapper.insert(report);

        for (Map.Entry<Long, int[]> entry : stats.entrySet()) {
            int[] counter = entry.getValue();
            AttendanceReportItem item = new AttendanceReportItem();
            item.setReportId(report.getId());
            item.setUserId(entry.getKey());
            item.setNickName(resolveNickName(entry.getKey(), names));
            String[] identity = resolveIdentity(entry.getKey());
            item.setClassName(identity[0]);
            item.setPhone(identity[1]);
            item.setShouldAttend(counter[0]);
            item.setAttended(counter[1]);
            item.setAbsent(counter[2]);
            item.setLate(counter[3]);
            item.setLeave(counter[4]);
            item.setRate(counter[0] == 0 ? 0.0
                    : BigDecimal.valueOf(counter[1] * 100.0 / counter[0])
                    .setScale(1, RoundingMode.HALF_UP).doubleValue());
            reportItemMapper.insert(item);
        }

        Map<String, Object> teamResult = new LinkedHashMap<>();
        teamResult.put("reportId", report.getId());
        teamResult.put("teamId", teamId);
        teamResult.put("sessions", sessions.size());
        teamResult.put("members", stats.size());
        return teamResult;
    }

    /**
     * 通过的请假是否与场次时间重叠：leave.start < session.end 且 leave.end > session.start
     */
    private boolean hasOverlappingLeave(List<LeaveRequest> leaves, Long userId, AttendanceSession session) {
        for (LeaveRequest leave : leaves) {
            if (!Objects.equals(leave.getUserId(), userId)) {
                continue;
            }
            if (leave.getStartTime().before(session.getEndTime())
                    && leave.getEndTime().after(session.getStartTime())) {
                return true;
            }
        }
        return false;
    }

    private String resolveNickName(Long userId, Map<Long, String> cache) {
        return cache.computeIfAbsent(userId, id -> {
            User user = userService.getById(id);
            return user == null ? null : user.getNickname();
        });
    }

    /**
     * 反查学生身份：[className, phone]。
     *
     * <p>学生账号 username 形如 {@code stu_{rosterId}}，据此反查 student_roster 取班级与手机号；
     * 手机号解析不到时回落 sys_user.phone；班级解析不到返回 null。
     */
    private String[] resolveIdentity(Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            return new String[]{null, null};
        }
        String className = null;
        String phone = user.getPhone();
        String username = user.getUsername();
        if (username != null && username.startsWith("stu_")) {
            try {
                long rosterId = Long.parseLong(username.substring("stu_".length()));
                StudentRoster roster = studentRosterMapper.selectById(rosterId);
                if (roster != null) {
                    if (roster.getClassName() != null) {
                        className = roster.getClassName();
                    }
                    if (roster.getPhone() != null) {
                        phone = roster.getPhone();
                    }
                }
            } catch (NumberFormatException ignore) {
                // 非标准 stu_ 前缀或非法 ID，忽略，回落 user.phone
            }
        }
        return new String[]{className, phone};
    }
}
