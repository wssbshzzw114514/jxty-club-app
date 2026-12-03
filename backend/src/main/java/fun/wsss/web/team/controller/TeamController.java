package fun.wsss.web.team.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.club.entity.ClubMemberVo;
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
import fun.wsss.web.roster.service.StudentAccountService;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.entity.TeamMemberRow;
import fun.wsss.web.team.entity.TeamMemberVo;
import fun.wsss.web.team.entity.TeamPage;
import fun.wsss.web.team.mapper.TeamMapper;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.teamapply.entity.TeamApply;
import fun.wsss.web.teamapply.mapper.TeamApplyMapper;
import fun.wsss.web.user.entity.User;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 社团控制器
 *
 * <p>v1.6 起补齐后台工作台需要的完整管理能力：社团增删改查、置顶切换、
 * 成员增删与角色调整；删除社团时级联清理成员记录（新闻保留但解除社团归属）。
 *
 * @author Wsssfun
 * @date 2024/11/1 21:26
 */
@RestController
@RequestMapping("/api/team")
public class TeamController {

    private final TeamService teamService;
    private final TeamMapper teamMapper;
    private final MemberMapper memberMapper;
    private final NewsMapper newsMapper;
    private final StudentRosterMapper studentRosterMapper;
    private final StudentAccountService studentAccountService;
    private final TeamApplyMapper teamApplyMapper;
    private final AttendanceSessionMapper attendanceSessionMapper;
    private final AttendanceRecordMapper attendanceRecordMapper;
    private final LeaveRequestMapper leaveRequestMapper;
    private final AttendanceReportMapper reportMapper;
    private final AttendanceReportItemMapper reportItemMapper;

    public TeamController(TeamService teamService, TeamMapper teamMapper,
                          MemberMapper memberMapper, NewsMapper newsMapper,
                          StudentRosterMapper studentRosterMapper,
                          StudentAccountService studentAccountService,
                          TeamApplyMapper teamApplyMapper,
                          AttendanceSessionMapper attendanceSessionMapper,
                          AttendanceRecordMapper attendanceRecordMapper,
                          LeaveRequestMapper leaveRequestMapper,
                          AttendanceReportMapper reportMapper,
                          AttendanceReportItemMapper reportItemMapper) {
        this.teamService = teamService;
        this.teamMapper = teamMapper;
        this.memberMapper = memberMapper;
        this.newsMapper = newsMapper;
        this.studentRosterMapper = studentRosterMapper;
        this.studentAccountService = studentAccountService;
        this.teamApplyMapper = teamApplyMapper;
        this.attendanceSessionMapper = attendanceSessionMapper;
        this.attendanceRecordMapper = attendanceRecordMapper;
        this.leaveRequestMapper = leaveRequestMapper;
        this.reportMapper = reportMapper;
        this.reportItemMapper = reportItemMapper;
    }

    /**
     * 新增社团
     *
     * @param team 社团信息
     * @return 结果
     */
    @PostMapping
    public ResultVo add(@RequestBody Team team) {
        if (StringUtils.isEmpty(team.getName())) {
            return ResultUtils.error("社团名称不能为空");
        }
        QueryWrapper<Team> same = new QueryWrapper<>();
        same.lambda().eq(Team::getName, team.getName().trim());
        if (teamService.count(same) > 0) {
            return ResultUtils.error("已存在同名社团");
        }
        team.setId(null);
        team.setName(team.getName().trim());
        if (team.getHasTop() == null) {
            team.setHasTop("0");
        }
        team.setCreateTime(new Date());
        if (teamService.save(team)) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("id", team.getId());
            return ResultUtils.success("新增成功", data);
        }
        return ResultUtils.error("新增失败");
    }

    /**
     * 编辑社团
     *
     * @param team 社团信息
     * @return 结果
     */
    @PutMapping
    public ResultVo edit(@RequestBody Team team) {
        if (team.getId() == null) {
            return ResultUtils.error("缺少社团ID");
        }
        Team exist = teamService.getById(team.getId());
        if (exist == null) {
            return ResultUtils.error("社团不存在");
        }
        if (StringUtils.isNotEmpty(team.getName())) {
            QueryWrapper<Team> same = new QueryWrapper<>();
            same.lambda().eq(Team::getName, team.getName().trim()).ne(Team::getId, team.getId());
            if (teamService.count(same) > 0) {
                return ResultUtils.error("已存在同名社团");
            }
            team.setName(team.getName().trim());
        }
        // 创建时间不允许被编辑覆盖
        team.setCreateTime(null);
        if (teamService.updateById(team)) {
            return ResultUtils.success("编辑成功");
        }
        return ResultUtils.error("编辑失败");
    }

    /**
     * 删除社团（级联清理成员，新闻保留但解除社团归属）
     *
     * @param id 社团ID
     * @return 结果
     */
    @DeleteMapping("/{id}")
    @Transactional(rollbackFor = Exception.class)
    public ResultVo delete(@PathVariable("id") Long id) {
        Team team = teamService.getById(id);
        if (team == null) {
            return ResultUtils.error("社团不存在");
        }
        Map<String, Object> cascade = purgeTeamDependencies(id);
        if (teamService.removeById(id)) {
            cascade.put("removedMembers", cascade.get("removedMembers"));
            cascade.put("teamName", team.getName());
            return ResultUtils.success("已删除社团「" + team.getName() + "」", cascade);
        }
        return ResultUtils.error("删除失败");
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
    private Map<String, Object> purgeTeamDependencies(Long teamId) {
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

    /**
     * 批量删除社团（超管/有社团权限的管理员）
     *
     * @param body {ids: [teamId...]}
     * @return 结果
     */
    @PostMapping("/batch-delete")
    @Transactional(rollbackFor = Exception.class)
    public ResultVo batchDelete(@RequestBody Map<String, List<Integer>> body) {
        List<Integer> ids = body == null ? null : body.get("ids");
        if (ids == null || ids.isEmpty()) {
            return ResultUtils.error("请选择要删除的社团");
        }
        int deleted = 0;
        for (Integer rawId : ids) {
            if (rawId == null) {
                continue;
            }
            Long teamId = rawId.longValue();
            purgeTeamDependencies(teamId);
            if (teamService.removeById(teamId)) {
                deleted++;
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deleted", deleted);
        return ResultUtils.success("已删除 " + deleted + " 个社团", data);
    }

    /**
     * 批量新增社团
     *
     * @param body {names: ["社团A", "社团B"], categoryId?}
     * @return 结果 {created, skipped}
     */
    @PostMapping("/batch-create")
    public ResultVo batchCreate(@RequestBody Map<String, Object> body) {
        Object namesObj = body == null ? null : body.get("names");
        if (!(namesObj instanceof List) || ((List<?>) namesObj).isEmpty()) {
            return ResultUtils.error("请提供社团名称列表");
        }
        Long categoryId = null;
        Object catObj = body.get("categoryId");
        if (catObj != null && !String.valueOf(catObj).isBlank()) {
            try {
                categoryId = Long.valueOf(String.valueOf(catObj));
            } catch (NumberFormatException ignore) {
                // 忽略非法分类
            }
        }
        int created = 0;
        int skipped = 0;
        for (Object raw : (List<?>) namesObj) {
            String name = raw == null ? "" : String.valueOf(raw).trim();
            if (name.isEmpty() || name.length() > 100) {
                skipped++;
                continue;
            }
            QueryWrapper<Team> same = new QueryWrapper<>();
            same.lambda().eq(Team::getName, name);
            if (teamService.count(same) > 0) {
                skipped++;
                continue;
            }
            Team team = new Team();
            team.setName(name);
            team.setCategoryId(categoryId);
            team.setHasTop("0");
            team.setCreateTime(new Date());
            if (teamService.save(team)) {
                created++;
            } else {
                skipped++;
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("created", created);
        data.put("skipped", skipped);
        return ResultUtils.success("已创建 " + created + " 个社团" + (skipped > 0 ? "，跳过 " + skipped + " 个" : ""), data);
    }

    /**
     * 切换推荐（置顶）状态
     *
     * @param id     社团ID
     * @param body   {hasTop: "0"/"1"}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PutMapping("/{id}/top")
    public ResultVo toggleTop(@PathVariable("id") Long id,
                              @RequestBody(required = false) Map<String, String> body,
                              @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        Team exist = teamService.getById(id);
        if (exist == null) {
            return ResultUtils.error("社团不存在");
        }
        String target = body == null ? null : body.get("hasTop");
        if (target == null) {
            target = "1".equals(exist.getHasTop()) ? "0" : "1";
        }
        UpdateWrapper<Team> update = new UpdateWrapper<>();
        update.lambda().eq(Team::getId, id).set(Team::getHasTop, "1".equals(target) ? "1" : "0");
        return teamService.update(update)
                ? ResultUtils.success("已" + ("1".equals(target) ? "设为推荐" : "取消推荐"))
                : ResultUtils.error("操作失败");
    }

    /**
     * 社团详情（门户/后台共用）
     *
     * @param id 社团ID
     * @return 社团信息
     */
    @GetMapping("/{id}")
    public ResultVo detail(@PathVariable("id") Long id) {
        Team team = teamService.getById(id);
        if (team == null) {
            return ResultUtils.error("社团不存在");
        }
        return ResultUtils.success("查询成功", team);
    }

    /**
     * 社团成员（门户展示，不返回手机号等隐私字段）
     *
     * @param id 社团ID
     * @return 成员列表
     */
    @GetMapping("/{id}/members")
    public ResultVo members(@PathVariable("id") Long id) {
        List<TeamMemberVo> list = teamMapper.selectMembers(id);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 社团成员（管理端，带 member 主键与班级手机号，可改角色/移除）
     *
     * @param id      社团ID
     * @param isAdmin 是否管理员
     * @return 成员行
     */
    @GetMapping("/{id}/member-rows")
    public ResultVo memberRows(@PathVariable("id") Long id,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        List<TeamMemberRow> rows = teamMapper.selectMemberRows(id);
        return ResultUtils.success("查询成功", rows);
    }

    /**
     * 添加成员（管理员）：可用 rosterId（花名册学生）或 userId 指定
     *
     * <p>学生首次加入时会自动建号（username=stu_{rosterId}，与学生端核验登录一致）。
     *
     * @param id      社团ID
     * @param body    {rosterId?/userId?, role?}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PostMapping("/{id}/member")
    @Transactional(rollbackFor = Exception.class)
    public ResultVo addMember(@PathVariable("id") Long id,
                              @RequestBody Map<String, String> body,
                              @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        Team team = teamService.getById(id);
        if (team == null) {
            return ResultUtils.error("社团不存在");
        }
        Long userId = parseLong(body.get("userId"));
        Long rosterId = parseLong(body.get("rosterId"));
        if (rosterId != null) {
            StudentRoster roster = studentRosterMapper.selectById(rosterId);
            if (roster == null) {
                return ResultUtils.error("花名册中找不到该学生");
            }
            userId = findOrCreateStudentUser(roster).getUserId();
        }
        if (userId == null) {
            return ResultUtils.error("请选择要加入的学生或用户");
        }
        QueryWrapper<Member> active = new QueryWrapper<>();
        active.lambda().eq(Member::getTeamId, id).eq(Member::getUserId, userId).eq(Member::getStatus, 1);
        if (memberMapper.selectCount(active) > 0) {
            return ResultUtils.error("该成员已在社团中");
        }
        int role = parseRole(body.get("role"));

        Member member = new Member();
        member.setTeamId(id);
        member.setUserId(userId);
        member.setRole(role);
        member.setStatus(1);
        member.setJoinTime(new Date());
        return memberMapper.insert(member) > 0
                ? ResultUtils.success("已加入社团")
                : ResultUtils.error("添加失败");
    }

    /**
     * 修改成员角色 / 状态（管理员）
     *
     * @param id       社团ID
     * @param memberId 成员记录ID
     * @param body     {role?, status?}
     * @param isAdmin  是否管理员
     * @return 结果
     */
    @PutMapping("/{id}/member/{memberId}")
    public ResultVo updateMember(@PathVariable("id") Long id,
                                 @PathVariable("memberId") Long memberId,
                                 @RequestBody Map<String, String> body,
                                 @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        Member member = memberMapper.selectById(memberId);
        if (member == null || !id.equals(member.getTeamId())) {
            return ResultUtils.error("成员记录不存在");
        }
        UpdateWrapper<Member> update = new UpdateWrapper<>();
        update.lambda().eq(Member::getId, memberId);
        Long role = parseLong(body.get("role"));
        if (role != null) {
            update.lambda().set(Member::getRole, role.intValue());
        }
        Long status = parseLong(body.get("status"));
        if (status != null) {
            update.lambda().set(Member::getStatus, status.intValue());
        }
        return memberMapper.update(null, update) > 0
                ? ResultUtils.success("已保存")
                : ResultUtils.error("保存失败");
    }

    /**
     * 移除成员（管理员，逻辑退出 status=0）
     *
     * @param id       社团ID
     * @param memberId 成员记录ID
     * @param isAdmin  是否管理员
     * @return 结果
     */
    @DeleteMapping("/{id}/member/{memberId}")
    public ResultVo removeMember(@PathVariable("id") Long id,
                                 @PathVariable("memberId") Long memberId,
                                 @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        Member member = memberMapper.selectById(memberId);
        if (member == null || !id.equals(member.getTeamId())) {
            return ResultUtils.error("成员记录不存在");
        }
        UpdateWrapper<Member> update = new UpdateWrapper<>();
        update.lambda().eq(Member::getId, memberId).set(Member::getStatus, 0);
        return memberMapper.update(null, update) > 0
                ? ResultUtils.success("已移除")
                : ResultUtils.error("移除失败");
    }

    /**
     * 联系社长（v1.3）：返回社长姓名 + 手机号（可能多位社长）
     *
     * @param id 社团ID
     * @return [{realName, phone}]
     */
    @GetMapping("/{id}/president")
    public ResultVo president(@PathVariable("id") Long id) {
        List<ClubMemberVo> members = memberMapper.selectClubMembers(id);
        List<Map<String, Object>> presidents = members.stream()
                .filter(m -> m.getRole() != null && m.getRole() == 2)
                .map(m -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("realName", m.getUserName());
                    item.put("phone", m.getPhone());
                    return item;
                })
                .collect(Collectors.toList());
        return ResultUtils.success("查询成功", presidents);
    }

    /**
     * 查询社团列表
     *
     * @param parm 查询条件
     * @return 结果
     */
    @GetMapping("/list")
    public ResultVo list(TeamPage parm) {
        IPage<Team> page = new Page<>(parm.getCurrentPage(), parm.getPageSize());
        QueryWrapper<Team> query = new QueryWrapper<>();
        query.lambda()
                .like(StringUtils.isNotEmpty(parm.getName()), Team::getName, parm.getName())
                .orderByAsc(Team::getCreateTime);
        IPage<Team> list = teamService.page(page, query);
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 查询置顶社团
     *
     * @return 结果
     */
    @GetMapping("/getTopTeam")
    public ResultVo getTopTeam() {
        QueryWrapper<Team> query = new QueryWrapper<>();
        query.lambda()
                .eq(Team::getHasTop, "1")
                .orderByAsc(Team::getCreateTime);
        return ResultUtils.success("查询成功", teamService.list(query));
    }

    private Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 角色解析：只允许 0 普通成员 / 1 管理员 / 2 社长 / 3 指导教师，非法值按普通成员
     */
    private int parseRole(String value) {
        Long role = parseLong(value);
        if (role == null) {
            return 0;
        }
        int code = role.intValue();
        return (code >= 0 && code <= 3) ? code : 0;
    }

    /**
     * 学生首次加入社团时建号，账号名与学生端核验登录一致（stu_{rosterId}）
     */
    private User findOrCreateStudentUser(StudentRoster roster) {
        return studentAccountService.ensureAccount(roster);
    }
}
