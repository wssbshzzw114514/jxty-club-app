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
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.StudentAccountService;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.entity.TeamArchive;
import fun.wsss.web.team.entity.TeamMemberRow;
import fun.wsss.web.team.entity.TeamMemberVo;
import fun.wsss.web.team.entity.TeamPage;
import fun.wsss.web.team.mapper.TeamArchiveMapper;
import fun.wsss.web.team.mapper.TeamMapper;
import fun.wsss.web.team.service.TeamArchiveService;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    private final TeamArchiveService teamArchiveService;
    private final TeamArchiveMapper teamArchiveMapper;
    private final MemberMapper memberMapper;
    private final StudentRosterMapper studentRosterMapper;
    private final StudentAccountService studentAccountService;
    private final fun.wsss.web.user.mapper.UserMapper userMapper;
    private final fun.wsss.web.webui.service.DangerTokenService dangerTokenService;

    public TeamController(TeamService teamService, TeamMapper teamMapper,
                          TeamArchiveService teamArchiveService,
                          TeamArchiveMapper teamArchiveMapper,
                          MemberMapper memberMapper,
                          StudentRosterMapper studentRosterMapper,
                          StudentAccountService studentAccountService,
                          fun.wsss.web.user.mapper.UserMapper userMapper,
                          fun.wsss.web.webui.service.DangerTokenService dangerTokenService) {
        this.teamService = teamService;
        this.teamMapper = teamMapper;
        this.teamArchiveService = teamArchiveService;
        this.teamArchiveMapper = teamArchiveMapper;
        this.memberMapper = memberMapper;
        this.studentRosterMapper = studentRosterMapper;
        this.studentAccountService = studentAccountService;
        this.userMapper = userMapper;
        this.dangerTokenService = dangerTokenService;
    }

    /**
     * v1.14 P1-06：高危删除的服务端二次确认。
     *
     * <p>WebUI/APP 的 confirmDanger 统一先调 verify-password，服务端记录 120 秒窗口；
     * 纯 API 绕过（只拿 token、没校验密码）在这里被拦下。
     */
    private ResultVo requireRecentPassword(Long userId) {
        if (!dangerTokenService.recentlyPasswordVerified(userId)) {
            return ResultUtils.error("请先完成管理员密码二次确认", StatusCode.FORBIDDEN);
        }
        return null;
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
        String missingAdvisor = missingTeacher(team.getLeader());
        if (missingAdvisor != null) {
            return ResultUtils.error("指导老师「" + missingAdvisor + "」不存在，请先在教师管理处新建账号",
                    StatusCode.BAD_REQUEST);
        }
        team.setId(null);
        team.setName(team.getName().trim());
        if (team.getHasTop() == null) {
            team.setHasTop("0");
        }
        team.setCreateTime(new Date());
        if (teamService.save(team)) {
            syncAdvisor(team);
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
        String missingAdvisor = missingTeacher(team.getLeader());
        if (missingAdvisor != null) {
            return ResultUtils.error("指导老师「" + missingAdvisor + "」不存在，请先在教师管理处新建账号",
                    StatusCode.BAD_REQUEST);
        }
        // 创建时间不允许被编辑覆盖
        team.setCreateTime(null);
        if (teamService.updateById(team)) {
            // v1.12：手填「指导老师」会同步绑定/创建教师账号并写 member.role=3，保证社团与教师账号互通
            syncAdvisor(team);
            return ResultUtils.success("编辑成功");
        }
        return ResultUtils.error("编辑失败");
    }

    /**
     * 删除社团（v1.8：先归档再清理，删错了可以从「已删除社团」找回）
     *
     * @param id 社团ID
     * @return 结果
     */
    @DeleteMapping("/{id}")
    @Transactional(rollbackFor = Exception.class)
    public ResultVo delete(@PathVariable("id") Long id,
                           @RequestAttribute(value = "userId", required = false) Long userId) {
        Team team = teamService.getById(id);
        if (team == null) {
            return ResultUtils.error("社团不存在");
        }
        ResultVo forbidden = requireRecentPassword(userId);
        if (forbidden != null) {
            return forbidden;
        }
        Map<String, Object> counts = teamArchiveService.archiveAndPurge(id, userId);
        return ResultUtils.success("已删除社团「" + team.getName() + "」（可在已删除社团中找回）", counts);
    }

    /**
     * 已删除社团列表（管理员）：可从中恢复
     *
     * @param isAdmin 是否管理员
     * @return 归档列表
     */
    @GetMapping("/archived")
    public ResultVo archived(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        QueryWrapper<TeamArchive> query = new QueryWrapper<>();
        query.lambda()
                .eq(TeamArchive::getStatus, 0)
                .orderByDesc(TeamArchive::getDeletedAt);
        List<TeamArchive> list = teamArchiveMapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (TeamArchive archive : list) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", archive.getId());
            row.put("teamId", archive.getTeamId());
            row.put("teamName", archive.getTeamName());
            row.put("categoryId", archive.getCategoryId());
            row.put("leader", archive.getLeader());
            row.put("location", archive.getLocation());
            row.put("deletedAt", archive.getDeletedAt());
            row.put("deletedByName", archive.getDeletedByName());
            rows.add(row);
        }
        return ResultUtils.success("查询成功", rows);
    }

    /**
     * 恢复已删除社团（管理员）
     *
     * @param archiveId 归档记录ID
     * @return 恢复结果
     */
    @PostMapping("/archive/{archiveId}/restore")
    public ResultVo restore(@PathVariable("archiveId") Long archiveId) {
        // 校验放在事务外：事务内抛异常再 catch 会把事务标记成 rollback-only，
        // 提交时抛 UnexpectedRollbackException，真实提示就被盖成「服务器内部错误」
        try {
            teamArchiveService.checkRestorable(archiveId);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage());
        }
        try {
            Map<String, Object> result = teamArchiveService.restore(archiveId);
            return ResultUtils.success("已恢复社团「" + result.get("teamName") + "」", result);
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage());
        }
    }

    /**
     * 彻底删除归档记录（不再找回）
     *
     * @param archiveId 归档记录ID
     * @return 结果
     */
    @DeleteMapping("/archive/{archiveId}")
    public ResultVo purgeArchive(@PathVariable("archiveId") Long archiveId,
                                 @RequestAttribute(value = "userId", required = false) Long userId) {
        TeamArchive archive = teamArchiveMapper.selectById(archiveId);
        if (archive == null) {
            return ResultUtils.error("归档记录不存在");
        }
        ResultVo forbidden = requireRecentPassword(userId);
        if (forbidden != null) {
            return forbidden;
        }
        return teamArchiveService.purgeArchive(archiveId)
                ? ResultUtils.success("归档记录已彻底删除")
                : ResultUtils.error("删除失败");
    }

    /**
     * 批量删除社团（超管/有社团权限的管理员）
     *
     * @param body {ids: [teamId...]}
     * @return 结果
     */
    @PostMapping("/batch-delete")
    @Transactional(rollbackFor = Exception.class)
    public ResultVo batchDelete(@RequestBody Map<String, List<Integer>> body,
                                @RequestAttribute(value = "userId", required = false) Long userId) {
        List<Integer> ids = body == null ? null : body.get("ids");
        if (ids == null || ids.isEmpty()) {
            return ResultUtils.error("请选择要删除的社团");
        }
        ResultVo forbidden = requireRecentPassword(userId);
        if (forbidden != null) {
            return forbidden;
        }
        int deleted = 0;
        for (Integer rawId : ids) {
            if (rawId == null) {
                continue;
            }
            Long teamId = rawId.longValue();
            if (teamService.getById(teamId) == null) {
                continue;
            }
            teamArchiveService.archiveAndPurge(teamId, userId);
            deleted++;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("deleted", deleted);
        return ResultUtils.success("已删除 " + deleted + " 个社团（可在已删除社团中找回）", data);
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
        // v1.11.1：详情里的「学生社长 / 指导老师」必须和成员角色实时同步，
        // 不能再拿 team.leader 这个手填自由文本冒充负责人。
        fillLeaders(List.of(team));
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
     * 可加入本社团的学生候选（v1.9）
     *
     * <p>「添加成员」弹窗的数据源：按班级 / 姓名 / 手机号筛选花名册，
     * 并标出谁已经在本社团，前端把已加入的置灰，避免选了又提示“已在社团中”。
     *
     * @param id        社团ID
     * @param className 班级（精确匹配，空白表示不限）
     * @param keyword   姓名 / 手机号 / 班级 模糊匹配
     * @param limit     最多返回条数（默认 300，上限 500）
     * @param isAdmin   是否管理员
     * @return {rows:[{rosterId, realName, className, phone, gender, semester, inTeam}], total}
     */
    @GetMapping("/{id}/member-candidates")
    public ResultVo memberCandidates(@PathVariable("id") Long id,
                                     @RequestParam(required = false) String className,
                                     @RequestParam(required = false) String keyword,
                                     @RequestParam(required = false, defaultValue = "300") Integer limit,
                                     @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        if (teamService.getById(id) == null) {
            return ResultUtils.error("社团不存在");
        }
        int size = limit == null ? 300 : Math.max(1, Math.min(limit, 500));

        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StudentRoster::getStatus, 1)
                .eq(StringUtils.isNotEmpty(className), StudentRoster::getClassName, className)
                .orderByAsc(StudentRoster::getClassName)
                .orderByAsc(StudentRoster::getId)
                .last("LIMIT " + size);
        if (StringUtils.isNotEmpty(keyword)) {
            String kw = keyword.trim();
            query.lambda().and(w -> w.like(StudentRoster::getRealName, kw)
                    .or().like(StudentRoster::getPhone, kw)
                    .or().like(StudentRoster::getClassName, kw));
        }
        List<StudentRoster> rosters = studentRosterMapper.selectList(query);

        // 本社团现有成员（只算在团状态）
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().eq(Member::getTeamId, id).eq(Member::getStatus, 1);
        Set<Long> memberUserIds = memberMapper.selectList(memberQuery).stream()
                .map(Member::getUserId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));

        // 花名册行 → 学生账号（stu_{id}），只查不建号
        Map<Long, Long> rosterToUser = new HashMap<>();
        List<String> usernames = rosters.stream().map(r -> "stu_" + r.getId()).collect(Collectors.toList());
        if (!usernames.isEmpty()) {
            QueryWrapper<User> userQuery = new QueryWrapper<>();
            userQuery.lambda().in(User::getUsername, usernames);
            for (User user : userMapper.selectList(userQuery)) {
                Long rosterId = parseStuUsername(user.getUsername());
                if (rosterId != null) {
                    rosterToUser.put(rosterId, user.getUserId());
                }
            }
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        for (StudentRoster roster : rosters) {
            Long userId = rosterToUser.get(roster.getId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rosterId", roster.getId());
            row.put("realName", roster.getRealName());
            row.put("className", roster.getClassName());
            row.put("phone", roster.getPhone());
            row.put("gender", roster.getGender());
            row.put("semester", roster.getSemester());
            row.put("inTeam", userId != null && memberUserIds.contains(userId));
            rows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("rows", rows);
        data.put("total", rows.size());
        data.put("limit", size);
        return ResultUtils.success("查询成功", data);
    }

    /** stu_{rosterId} → rosterId，非学生账号返回 null */
    private Long parseStuUsername(String username) {
        if (username == null || !username.startsWith("stu_")) {
            return null;
        }
        try {
            return Long.parseLong(username.substring(4));
        } catch (NumberFormatException e) {
            return null;
        }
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
            try {
                User studentUser = findOrCreateStudentUser(roster);
                if (studentUser == null || studentUser.getUserId() == null) {
                    return ResultUtils.error("学生账号创建失败，请检查花名册信息是否完整");
                }
                userId = studentUser.getUserId();
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger(TeamController.class)
                        .warn("创建学生账号失败 rosterId={}", rosterId, e);
                return ResultUtils.error("学生账号创建失败：" + e.getMessage());
            }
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
        // v1.11：花名册里都是学生，学生不能被设成「指导教师」。
        // 指导教师管理社团走「教师管理 → 绑定社团」，与此处无关。
        if (rosterId != null && role == 3) {
            return ResultUtils.error("学生不能被设为指导教师；指导教师请在「教师管理」里绑定社团",
                    StatusCode.BAD_REQUEST);
        }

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
     * 批量添加成员（管理员）：一次把多名花名册学生加入社团
     *
     * <p>支持按班级勾选后批量提交：前端先调 {@code GET /api/roster/list?className=xxx}
     * 拿到该班学生，再把选中的 rosterId 一次性传进来。
     *
     * @param id      社团ID
     * @param body    {rosterIds: [..], role?}
     * @param isAdmin 是否管理员
     * @return 结果 {added, skipped, skippedDetail}
     */
    @PostMapping("/{id}/members/batch-add")
    public ResultVo batchAddMembers(@PathVariable("id") Long id,
                                    @RequestBody Map<String, Object> body,
                                    @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        Team team = teamService.getById(id);
        if (team == null) {
            return ResultUtils.error("社团不存在");
        }
        Object rawIds = body == null ? null : body.get("rosterIds");
        if (!(rawIds instanceof List) || ((List<?>) rawIds).isEmpty()) {
            return ResultUtils.error("请选择要加入的学生");
        }
        int role = parseRole(body.get("role") == null ? null : String.valueOf(body.get("role")));
        // v1.11：批量添加的对象全是花名册学生，不允许设成「指导教师」
        if (role == 3) {
            return ResultUtils.error("学生不能被设为指导教师；指导教师请在「教师管理」里绑定社团",
                    StatusCode.BAD_REQUEST);
        }
        List<Map<String, Object>> skipped = new ArrayList<>();
        int added = 0;
        for (Object rawId : (List<?>) rawIds) {
            Long rosterId = parseLong(rawId == null ? null : String.valueOf(rawId));
            if (rosterId == null) {
                skipped.add(skippedRow(rawId, "花名册ID不合法"));
                continue;
            }
            // v1.10：逐条独立处理，单个学生失败不能把整批回滚（否则会出现
            // 「提示已加入 N 名，成员列表却是空的」）
            try {
                StudentRoster roster = studentRosterMapper.selectById(rosterId);
                if (roster == null) {
                    skipped.add(skippedRow(rosterId, "花名册中找不到该学生"));
                    continue;
                }
                User user = findOrCreateStudentUser(roster);
                if (user == null || user.getUserId() == null) {
                    skipped.add(skippedRow(rosterId, roster.getRealName() + " 账号创建失败"));
                    continue;
                }
                QueryWrapper<Member> active = new QueryWrapper<>();
                active.lambda().eq(Member::getTeamId, id)
                        .eq(Member::getUserId, user.getUserId())
                        .eq(Member::getStatus, 1);
                if (memberMapper.selectCount(active) > 0) {
                    skipped.add(skippedRow(rosterId, roster.getRealName() + " 已在社团中"));
                    continue;
                }
                Member member = new Member();
                member.setTeamId(id);
                member.setUserId(user.getUserId());
                member.setRole(role);
                member.setStatus(1);
                member.setJoinTime(new Date());
                if (memberMapper.insert(member) > 0) {
                    added++;
                } else {
                    skipped.add(skippedRow(rosterId, roster.getRealName() + " 添加失败"));
                }
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger(TeamController.class)
                        .warn("批量加成员失败 teamId={} rosterId={}", id, rosterId, e);
                skipped.add(skippedRow(rosterId, "添加异常：" + e.getMessage()));
            }
        }
        QueryWrapper<Member> countQuery = new QueryWrapper<>();
        countQuery.lambda().eq(Member::getTeamId, id).eq(Member::getStatus, 1);
        long totalMembers = memberMapper.selectCount(countQuery);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("added", added);
        data.put("skipped", skipped.size());
        data.put("skippedDetail", skipped);
        data.put("totalMembers", totalMembers);
        return ResultUtils.success("已加入 " + added + " 名成员"
                + (skipped.isEmpty() ? "" : "，跳过 " + skipped.size() + " 名"), data);
    }

    private Map<String, Object> skippedRow(Object id, String reason) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("rosterId", id);
        row.put("reason", reason);
        return row;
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
            int code = role.intValue();
            if (code != 0 && code != 2 && code != 3) {
                // v1.10.1：平台管理员不参与社团活动，role=1（旧社团管理员）已废除。
                // 以前这里原样落库，前端下拉选了「管理员」就会写出一个有职无权、也删不掉的脏角色。
                return ResultUtils.error("角色只能是普通成员、社长或指导教师；"
                        + "平台管理员不参与社团活动，请在「管理员账号」里维护", StatusCode.BAD_REQUEST);
            }
            // v1.11：学生账号不能是「指导教师」（指导教师是教师账号在「教师管理」里绑定）
            if (code == 3) {
                User target = userMapper.selectById(member.getUserId());
                boolean isStudent = target != null && target.getUsername() != null
                        && target.getUsername().startsWith("stu_")
                        && UserKindUtils.resolve(target) == UserKindUtils.KIND_STUDENT;
                if (isStudent) {
                    return ResultUtils.error("学生不能被设为指导教师；指导教师请在「教师管理」里绑定社团",
                            StatusCode.BAD_REQUEST);
                }
            }
            update.lambda().set(Member::getRole, code);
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
        // 统一关键字模糊搜索（v1.11.1）：名称 / 指导老师手填备注 / 地点 / 现任学生社长或指导老师姓名
        if (StringUtils.isNotEmpty(parm.getKeyword())) {
            String kw = parm.getKeyword().trim();
            List<Long> leaderTeamIds = teamIdsOfLeaderName(kw);
            query.lambda().and(w -> {
                w.like(Team::getName, kw).or().like(Team::getLeader, kw).or().like(Team::getLocation, kw);
                if (!leaderTeamIds.isEmpty()) {
                    w.or().in(Team::getId, leaderTeamIds);
                }
            });
        }
        IPage<Team> list = teamService.page(page, query);
        fillLeaders(list.getRecords());
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 按姓名反查「这个人担任社长/指导老师」的社团，供社团列表关键字搜索使用。
     */
    private List<Long> teamIdsOfLeaderName(String keyword) {
        QueryWrapper<User> userQuery = new QueryWrapper<>();
        userQuery.lambda().like(User::getNickname, keyword);
        List<Long> userIds = userMapper.selectList(userQuery).stream()
                .map(User::getUserId).collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return new ArrayList<>();
        }
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().in(Member::getUserId, userIds)
                .in(Member::getRole, List.of(2, 3)).eq(Member::getStatus, 1);
        return memberMapper.selectList(memberQuery).stream()
                .map(Member::getTeamId).distinct().collect(Collectors.toList());
    }

    /**
     * 给社团列表/详情补上「学生社长」「指导老师」两列（v1.11.1）
     *
     * <p>数据源只有一处：{@code member.role}（2 学生社长 / 3 指导教师），
     * 与「社长管理」「教师管理」「成员管理」页面看到的身份完全一致。
     * 批量查询避免逐社团查库，成员或账号缺失时跳过，不抛异常拖垮整页。
     */
    private void fillLeaders(List<Team> teams) {
        if (teams == null || teams.isEmpty()) {
            return;
        }
        List<Long> teamIds = teams.stream().map(Team::getId)
                .filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList());
        if (teamIds.isEmpty()) {
            return;
        }
        QueryWrapper<Member> memberQuery = new QueryWrapper<>();
        memberQuery.lambda().in(Member::getTeamId, teamIds)
                .in(Member::getRole, List.of(2, 3)).eq(Member::getStatus, 1)
                .orderByAsc(Member::getId);
        List<Member> members = memberMapper.selectList(memberQuery);
        if (members.isEmpty()) {
            teams.forEach(t -> { t.setStudentLeader(""); t.setAdvisor(""); });
            return;
        }
        List<Long> userIds = members.stream().map(Member::getUserId)
                .filter(java.util.Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, User> users = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (User user : userMapper.selectBatchIds(userIds)) {
                users.put(user.getUserId(), user);
            }
        }
        Map<Long, String> rosterNames = new HashMap<>();
        for (User user : users.values()) {
            Long rosterId = parseStuUsername(user.getUsername());
            if (rosterId != null) {
                StudentRoster roster = studentRosterMapper.selectById(rosterId);
                if (roster != null && roster.getRealName() != null && !roster.getRealName().isBlank()) {
                    rosterNames.put(user.getUserId(), roster.getRealName());
                }
            }
        }
        Map<Long, List<String>> presidents = new HashMap<>();
        Map<Long, List<String>> advisors = new HashMap<>();
        for (Member member : members) {
            User user = users.get(member.getUserId());
            String name = rosterNames.get(member.getUserId());
            if (name == null && user != null && user.getNickname() != null && !user.getNickname().isBlank()) {
                name = user.getNickname();
            }
            if (name == null || name.isBlank()) {
                continue;
            }
            Integer role = member.getRole();
            if (role != null && role == 2) {
                presidents.computeIfAbsent(member.getTeamId(), k -> new ArrayList<>()).add(name);
            } else if (role != null && role == 3) {
                advisors.computeIfAbsent(member.getTeamId(), k -> new ArrayList<>()).add(name);
            }
        }
        for (Team team : teams) {
            team.setStudentLeader(String.join("、", presidents.getOrDefault(team.getId(), List.of())));
            String advisor = String.join("、", advisors.getOrDefault(team.getId(), List.of()));
            // v1.12：历史社团手填过「指导老师」备注但没建 member.role=3 时回落到备注，
            // 保证「填了老师名却在表格里看不见」的老数据也能显示出来。
            if (advisor.isBlank() && team.getLeader() != null && !team.getLeader().isBlank()) {
                advisor = team.getLeader().trim();
            }
            team.setAdvisor(advisor);
        }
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
        // v1.10.1：role=1（旧「社团管理员」）早已废除，平台管理员也不参与社团活动。
        // 历史上前端下拉里还留着「管理员」选项，选中后会把 role 写成 1，
        // 资料上看着像社团干部、实际没有任何权限。这里统一归零。
        return (code == 2 || code == 3) ? code : 0;
    }

    /**
     * 学生首次加入社团时建号，账号名与学生端核验登录一致（stu_{rosterId}）
     */
    private User findOrCreateStudentUser(StudentRoster roster) {
        return studentAccountService.ensureAccount(roster);
    }

    /**
     * 把 team.leader（指导老师）绑定为已有教师账号 + member.role=3
     *
     * <p>v1.12.2 起不再自动创建教师账号：手填的名字必须在「教师管理」里已存在，
     * 否则 {@link #missingTeacher(String)} 会拒绝保存并给出明确提示。
     *
     * @param team 社团（含 id 与 leader 备注）
     */
    private void syncAdvisor(Team team) {
        if (team == null || team.getId() == null) {
            return;
        }
        for (String name : splitAdvisorNames(team.getLeader())) {
            User teacher = findTeacherByName(name);
            if (teacher == null || teacher.getUserId() == null) {
                continue;
            }
            bindTeacherToTeam(team.getId(), teacher.getUserId());
        }
    }

    /** 返回第一个不存在的指导老师姓名；全部存在（或留空）时返回 null */
    private String missingTeacher(String leader) {
        for (String name : splitAdvisorNames(leader)) {
            if (findTeacherByName(name) == null) {
                return name;
            }
        }
        return null;
    }

    /** 按「、，,；; 空格」拆出多个指导教师姓名 */
    private List<String> splitAdvisorNames(String raw) {
        List<String> names = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return names;
        }
        for (String part : raw.split("[、，,；;\\s]+")) {
            String name = part.trim();
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    /** 姓名或登录名都能命中；只认状态正常的教师账号 */
    private User findTeacherByName(String name) {
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getUserKind, UserKindUtils.KIND_TEACHER)
                .eq(User::getStatus, 1)
                .and(w -> w.eq(User::getNickname, name).or().eq(User::getUsername, name))
                .last("LIMIT 1");
        return userMapper.selectOne(query);
    }

    private void bindTeacherToTeam(Long teamId, Long teacherUserId) {
        QueryWrapper<Member> exists = new QueryWrapper<>();
        exists.lambda().eq(Member::getTeamId, teamId)
                .eq(Member::getUserId, teacherUserId)
                .eq(Member::getRole, 3)
                .eq(Member::getStatus, 1);
        if (memberMapper.selectCount(exists) > 0) {
            return;
        }
        Member member = new Member();
        member.setTeamId(teamId);
        member.setUserId(teacherUserId);
        member.setRole(3);
        member.setStatus(1);
        member.setJoinTime(new Date());
        memberMapper.insert(member);
    }
}
