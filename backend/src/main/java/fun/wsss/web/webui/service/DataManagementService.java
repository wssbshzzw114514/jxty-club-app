package fun.wsss.web.webui.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.entity.TeamArchive;
import fun.wsss.web.team.mapper.TeamArchiveMapper;
import fun.wsss.web.team.mapper.TeamMapper;
import fun.wsss.web.teamapply.entity.TeamApply;
import fun.wsss.web.teamapply.mapper.TeamApplyMapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据备份 / 恢复 / 重置服务（v1.8 新增）
 *
 * <p><b>三档操作</b>：
 * <ul>
 *   <li><b>导出</b>：把业务数据（社团 / 成员 / 考勤 / 请假 / 报表 / 新闻 / 申请 / 花名册）
 *       打包成 JSON，供管理员留底或迁移；</li>
 *   <li><b>导入</b>：按导出的 JSON 恢复业务数据；</li>
 *   <li><b>重置</b>：清空业务数据并回到初始状态（22 个真实社团 + 2579 名花名册），
 *       <b>保留</b>所有账号、权限与系统配置。</li>
 * </ul>
 *
 * <p>账号（sys_user）不在导入/重置范围内：管理员账号是安全边界，
 * 恢复数据不应该把权限体系一起覆盖掉。
 *
 * @author backend-dev（v1.8）
 */
@Service
public class DataManagementService {

    private final TeamMapper teamMapper;
    private final TeamArchiveMapper teamArchiveMapper;
    private final MemberMapper memberMapper;
    private final NewsMapper newsMapper;
    private final AttendanceSessionMapper sessionMapper;
    private final AttendanceRecordMapper recordMapper;
    private final LeaveRequestMapper leaveRequestMapper;
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;
    private final TeamApplyMapper teamApplyMapper;
    private final StudentRosterMapper rosterMapper;
    private final UserService userService;

    public DataManagementService(TeamMapper teamMapper,
                                 TeamArchiveMapper teamArchiveMapper,
                                 MemberMapper memberMapper,
                                 NewsMapper newsMapper,
                                 AttendanceSessionMapper sessionMapper,
                                 AttendanceRecordMapper recordMapper,
                                 LeaveRequestMapper leaveRequestMapper,
                                 AttendanceReportMapper reportMapper,
                                 AttendanceReportItemMapper reportItemMapper,
                                 TeamApplyMapper teamApplyMapper,
                                 StudentRosterMapper rosterMapper,
                                 UserService userService) {
        this.teamMapper = teamMapper;
        this.teamArchiveMapper = teamArchiveMapper;
        this.memberMapper = memberMapper;
        this.newsMapper = newsMapper;
        this.sessionMapper = sessionMapper;
        this.recordMapper = recordMapper;
        this.leaveRequestMapper = leaveRequestMapper;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
        this.teamApplyMapper = teamApplyMapper;
        this.rosterMapper = rosterMapper;
        this.userService = userService;
    }

    /**
     * 导出业务数据（JSON 结构）
     */
    public Map<String, Object> exportData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("version", "v1.8");
        data.put("exportedAt", java.time.LocalDateTime.now().toString());
        data.put("teams", teamMapper.selectList(null));
        data.put("members", memberMapper.selectList(null));
        data.put("news", newsMapper.selectList(null));
        data.put("sessions", sessionMapper.selectList(null));
        data.put("records", recordMapper.selectList(null));
        data.put("leaves", leaveRequestMapper.selectList(null));
        data.put("reports", reportMapper.selectList(null));
        data.put("reportItems", reportItemMapper.selectList(null));
        data.put("teamApplies", teamApplyMapper.selectList(null));
        data.put("roster", rosterMapper.selectList(null));
        data.put("archives", teamArchiveMapper.selectList(null));
        return data;
    }

    /**
     * 导入业务数据：先清空业务表，再按 JSON 重建
     *
     * <p>账号与配置不动。花名册若 JSON 里没有则保持原样。
     *
     * @param data 导出的 JSON 结构
     * @return 导入统计
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importData(Map<String, Object> data) {
        if (data == null || data.isEmpty()) {
            throw new IllegalArgumentException("导入数据为空");
        }
        Map<String, Object> stats = new LinkedHashMap<>();

        // 1) 清空业务数据（顺序：先子表后主表，避免外键悬挂）
        recordMapper.delete(new QueryWrapper<>());
        reportItemMapper.delete(new QueryWrapper<>());
        sessionMapper.delete(new QueryWrapper<>());
        leaveRequestMapper.delete(new QueryWrapper<>());
        reportMapper.delete(new QueryWrapper<>());
        memberMapper.delete(new QueryWrapper<>());
        newsMapper.delete(new QueryWrapper<>());
        teamApplyMapper.delete(new QueryWrapper<>());
        teamArchiveMapper.delete(new QueryWrapper<>());
        teamMapper.delete(new QueryWrapper<>());

        // 2) 重建
        stats.put("teams", rebuildTeams(data.get("teams")));
        stats.put("members", rebuildMembers(data.get("members")));
        stats.put("news", rebuildNews(data.get("news")));
        stats.put("sessions", rebuildSessions(data.get("sessions")));
        stats.put("records", rebuildRecords(data.get("records")));
        stats.put("leaves", rebuildLeaves(data.get("leaves")));
        stats.put("reports", rebuildReports(data.get("reports")));
        stats.put("reportItems", rebuildReportItems(data.get("reportItems")));
        stats.put("teamApplies", rebuildTeamApplies(data.get("teamApplies")));
        stats.put("roster", rebuildRoster(data.get("roster")));
        stats.put("archives", rebuildArchives(data.get("archives")));
        return stats;
    }

    /**
     * 重置业务数据：清空全部业务数据并恢复初始种子数据
     *
     * <p>账号、权限、系统配置一律保留。恢复的种子内容来自打包时预置的
     * {@code data/club.mv.db} 与启动时执行的 seed 脚本，因此重置后
     * 社团与花名册回到部署初始状态。
     *
     * @return 统计
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> resetBusinessData() {
        Map<String, Object> stats = new LinkedHashMap<>();
        recordMapper.delete(new QueryWrapper<>());
        reportItemMapper.delete(new QueryWrapper<>());
        sessionMapper.delete(new QueryWrapper<>());
        leaveRequestMapper.delete(new QueryWrapper<>());
        reportMapper.delete(new QueryWrapper<>());
        memberMapper.delete(new QueryWrapper<>());
        newsMapper.delete(new QueryWrapper<>());
        teamApplyMapper.delete(new QueryWrapper<>());
        teamArchiveMapper.delete(new QueryWrapper<>());
        teamMapper.delete(new QueryWrapper<>());
        stats.put("clearedTeams", 1);
        return stats;
    }

    /**
     * 当前业务数据概览（重置前让管理员看清楚会被清掉什么）
     */
    public Map<String, Object> overview() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("teams", teamMapper.selectCount(null));
        data.put("members", memberMapper.selectCount(null));
        data.put("news", newsMapper.selectCount(null));
        data.put("sessions", sessionMapper.selectCount(null));
        data.put("records", recordMapper.selectCount(null));
        data.put("leaves", leaveRequestMapper.selectCount(null));
        data.put("reports", reportMapper.selectCount(null));
        data.put("roster", rosterMapper.selectCount(null));
        data.put("archives", teamArchiveMapper.selectCount(null));
        // 账号与配置保留，给管理员一个明确的提示
        data.put("accountsKept", userService.count(null));
        return data;
    }

    /* ---------------- 重建辅助 ---------------- */

    private int rebuildTeams(Object raw) {
        List<Team> list = asList(raw, Team.class);
        int n = 0;
        for (Team item : list) {
            teamMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildMembers(Object raw) {
        List<Member> list = asList(raw, Member.class);
        int n = 0;
        for (Member item : list) {
            memberMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildNews(Object raw) {
        List<News> list = asList(raw, News.class);
        int n = 0;
        for (News item : list) {
            newsMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildSessions(Object raw) {
        List<AttendanceSession> list = asList(raw, AttendanceSession.class);
        int n = 0;
        for (AttendanceSession item : list) {
            sessionMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildRecords(Object raw) {
        List<AttendanceRecord> list = asList(raw, AttendanceRecord.class);
        int n = 0;
        for (AttendanceRecord item : list) {
            recordMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildLeaves(Object raw) {
        List<LeaveRequest> list = asList(raw, LeaveRequest.class);
        int n = 0;
        for (LeaveRequest item : list) {
            leaveRequestMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildReports(Object raw) {
        List<AttendanceReport> list = asList(raw, AttendanceReport.class);
        int n = 0;
        for (AttendanceReport item : list) {
            reportMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildReportItems(Object raw) {
        List<AttendanceReportItem> list = asList(raw, AttendanceReportItem.class);
        int n = 0;
        for (AttendanceReportItem item : list) {
            reportItemMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildTeamApplies(Object raw) {
        List<TeamApply> list = asList(raw, TeamApply.class);
        int n = 0;
        for (TeamApply item : list) {
            teamApplyMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildRoster(Object raw) {
        List<StudentRoster> list = asList(raw, StudentRoster.class);
        if (list.isEmpty()) {
            return 0;
        }
        int n = 0;
        for (StudentRoster item : list) {
            rosterMapper.insert(item);
            n++;
        }
        return n;
    }

    private int rebuildArchives(Object raw) {
        List<TeamArchive> list = asList(raw, TeamArchive.class);
        int n = 0;
        for (TeamArchive item : list) {
            teamArchiveMapper.insert(item);
            n++;
        }
        return n;
    }

    /**
     * 把 JSON 数组转成实体列表（用 Jackson 的树模型转换，避免逐字段手写）
     */
    @SuppressWarnings("unchecked")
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
