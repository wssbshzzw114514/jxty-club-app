package fun.wsss.web.president.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.mapper.MemberMapper;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.service.StudentAccountService;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 社长管理（v1.10）
 *
 * <p>社长 = member.role=2 且 status=1 的学生。本板块让管理员集中查看所有社长、
 * 任命 / 免去社长、维护社长联系方式；社长本人也可以通过 {@code PUT /api/president/me}
 * 在客户端修改自己的联系电话（写 sys_user.phone，与学生登录账号同源）。
 *
 * <p>一个学生可以同时担任多个社团的社长；免去社长只把角色改回普通成员，不退出社团。
 *
 * @author backend-dev（jxty-club-app v1.10）
 */
@RestController
@RequestMapping("/api/president")
public class PresidentController {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");

    private final MemberService memberService;
    private final MemberMapper memberMapper;
    private final UserService userService;
    private final TeamService teamService;
    private final StudentRosterMapper studentRosterMapper;
    private final StudentAccountService studentAccountService;

    public PresidentController(MemberService memberService,
                               MemberMapper memberMapper,
                               UserService userService,
                               TeamService teamService,
                               StudentRosterMapper studentRosterMapper,
                               StudentAccountService studentAccountService) {
        this.memberService = memberService;
        this.memberMapper = memberMapper;
        this.userService = userService;
        this.teamService = teamService;
        this.studentRosterMapper = studentRosterMapper;
        this.studentAccountService = studentAccountService;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /**
     * 社长列表（分页）
     *
     * @param keyword  姓名 / 手机号 / 班级 / 社团 模糊搜索
     * @param teamId   社团筛选
     * @param page     页码
     * @param size     每页条数
     * @param isAdmin  是否管理员
     * @return 分页社长
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(required = false) String keyword,
                         @RequestParam(required = false) Long teamId,
                         @RequestParam(defaultValue = "1") Integer page,
                         @RequestParam(defaultValue = "20") Integer size,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda()
                .eq(Member::getRole, 2)
                .eq(Member::getStatus, 1)
                .eq(teamId != null, Member::getTeamId, teamId)
                .orderByAsc(Member::getTeamId)
                .orderByDesc(Member::getId);

        if (StringUtils.isNotEmpty(keyword)) {
            String kw = keyword.trim();
            List<Long> userIds = new ArrayList<>();
            List<Long> teamIds = new ArrayList<>();
            QueryWrapper<User> userQuery = new QueryWrapper<>();
            userQuery.lambda().and(w -> w.like(User::getNickname, kw)
                    .or().like(User::getPhone, kw)
                    .or().like(User::getUsername, kw));
            for (User user : userService.list(userQuery)) {
                userIds.add(user.getUserId());
            }
            QueryWrapper<Team> teamQuery = new QueryWrapper<>();
            teamQuery.lambda().like(Team::getName, kw);
            for (Team team : teamService.list(teamQuery)) {
                teamIds.add(team.getId());
            }
            if (userIds.isEmpty() && teamIds.isEmpty()) {
                Map<String, Object> empty = new LinkedHashMap<>();
                empty.put("total", 0);
                empty.put("records", new ArrayList<>());
                return ResultUtils.success("查询成功", empty);
            }
            query.lambda().and(w -> {
                if (!userIds.isEmpty()) {
                    w.in(Member::getUserId, userIds);
                }
                if (!teamIds.isEmpty()) {
                    if (!userIds.isEmpty()) {
                        w.or();
                    }
                    w.in(Member::getTeamId, teamIds);
                }
            });
        }

        Page<Member> paging = new Page<>(page, size);
        IPage<Member> result = memberService.page(paging, query);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Member member : result.getRecords()) {
            rows.add(toRow(member));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", result.getTotal());
        data.put("records", rows);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 任命社长（学生可以同时担任多个社团的社长）
     *
     * @param body    {rosterId?/userId?, teamId, phone?}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    public ResultVo create(@RequestBody Map<String, Object> body,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Long teamId = parseLong(body == null ? null : body.get("teamId"));
        Long rosterId = parseLong(body == null ? null : body.get("rosterId"));
        Long userId = parseLong(body == null ? null : body.get("userId"));
        String phone = body == null || body.get("phone") == null ? null : String.valueOf(body.get("phone")).trim();
        if (teamId == null || teamService.getById(teamId) == null) {
            return ResultUtils.error("请选择社团");
        }
        if (rosterId != null) {
            StudentRoster roster = studentRosterMapper.selectById(rosterId);
            if (roster == null) {
                return ResultUtils.error("花名册中找不到该学生");
            }
            User student = studentAccountService.ensureAccount(roster);
            userId = student.getUserId();
        }
        if (userId == null) {
            return ResultUtils.error("请选择要任命的学生");
        }
        User user = userService.getById(userId);
        if (user == null) {
            return ResultUtils.error("学生账号不存在");
        }
        if (phone != null && !phone.isEmpty() && !PHONE_PATTERN.matcher(phone).matches()) {
            return ResultUtils.error("手机号格式不正确（应为 11 位、1 开头）", StatusCode.BAD_REQUEST);
        }
        if (phone != null && !phone.isEmpty()) {
            UpdateWrapper<User> updatePhone = new UpdateWrapper<>();
            updatePhone.lambda().eq(User::getUserId, userId).set(User::getPhone, phone);
            userService.update(updatePhone);
        }

        QueryWrapper<Member> exists = new QueryWrapper<>();
        exists.lambda().eq(Member::getTeamId, teamId).eq(Member::getUserId, userId).eq(Member::getStatus, 1);
        Member existing = memberService.list(exists).stream().findFirst().orElse(null);
        if (existing != null) {
            if (existing.getRole() != null && existing.getRole() == 2) {
                return ResultUtils.error("该学生已经是这个社团的社长");
            }
            UpdateWrapper<Member> update = new UpdateWrapper<>();
            update.lambda().eq(Member::getId, existing.getId()).set(Member::getRole, 2);
            memberService.update(update);
        } else {
            Member member = new Member();
            member.setTeamId(teamId);
            member.setUserId(userId);
            member.setRole(2);
            member.setStatus(1);
            member.setJoinTime(new Date());
            memberMapper.insert(member);
        }
        return ResultUtils.success("已任命为社长");
    }

    /**
     * 修改社长（更换联系方式；也支持把普通成员直接设为社长）
     *
     * @param memberId 成员记录ID
     * @param body     {phone?, role?}
     * @param isAdmin  是否管理员
     * @return 结果
     */
    @PutMapping("/{memberId}")
    @Transactional(rollbackFor = Exception.class)
    public ResultVo update(@PathVariable("memberId") Long memberId,
                           @RequestBody Map<String, Object> body,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Member member = memberMapper.selectById(memberId);
        if (member == null) {
            return ResultUtils.error("成员记录不存在");
        }
        String phone = body == null || body.get("phone") == null ? null : String.valueOf(body.get("phone")).trim();
        if (phone != null && !phone.isEmpty() && !PHONE_PATTERN.matcher(phone).matches()) {
            return ResultUtils.error("手机号格式不正确（应为 11 位、1 开头）", StatusCode.BAD_REQUEST);
        }
        if (phone != null) {
            UpdateWrapper<User> update = new UpdateWrapper<>();
            update.lambda().eq(User::getUserId, member.getUserId())
                    .set(User::getPhone, phone.isEmpty() ? null : phone);
            userService.update(update);
        }
        Long role = parseLong(body == null ? null : body.get("role"));
        if (role != null) {
            // v1.14 P1-05：学生成员仅允许 0（普通成员）/ 2（社长）。
            // role=3 是教师专属，只能由教师管理接口绑定；role=1 已废除。
            if (role != 0 && role != 2) {
                return ResultUtils.error("社长管理仅支持普通成员(0)与社长(2)角色", StatusCode.BAD_REQUEST);
            }
            UpdateWrapper<Member> updateRole = new UpdateWrapper<>();
            updateRole.lambda().eq(Member::getId, memberId).set(Member::getRole, role.intValue());
            memberService.update(updateRole);
        }
        return ResultUtils.success("已保存");
    }

    /**
     * 免去社长（角色改回普通成员，不退出社团）
     *
     * @param memberId 成员记录ID
     * @param isAdmin  是否管理员
     * @return 结果
     */
    @DeleteMapping("/{memberId}")
    public ResultVo remove(@PathVariable("memberId") Long memberId,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Member member = memberMapper.selectById(memberId);
        if (member == null) {
            return ResultUtils.error("成员记录不存在");
        }
        if (member.getRole() == null || member.getRole() != 2) {
            return ResultUtils.error("该成员不是社长");
        }
        UpdateWrapper<Member> update = new UpdateWrapper<>();
        update.lambda().eq(Member::getId, memberId).set(Member::getRole, 0);
        return memberService.update(update)
                ? ResultUtils.success("已免去社长职务，该学生仍保留社团成员身份")
                : ResultUtils.error("操作失败");
    }

    /**
     * 社长本人修改自己的联系方式（客户端用）
     *
     * @param body   {phone}
     * @param userId 当前登录用户
     * @return 结果
     */
    @PutMapping("/me")
    public ResultVo updateMine(@RequestBody Map<String, Object> body,
                               @RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda().eq(Member::getUserId, userId).eq(Member::getRole, 2).eq(Member::getStatus, 1);
        if (memberService.count(query) == 0) {
            return ResultUtils.error("只有社长可以在这里修改联系方式", StatusCode.FORBIDDEN);
        }
        String phone = body == null || body.get("phone") == null ? "" : String.valueOf(body.get("phone")).trim();
        if (!phone.isEmpty() && !PHONE_PATTERN.matcher(phone).matches()) {
            return ResultUtils.error("手机号格式不正确（应为 11 位、1 开头）", StatusCode.BAD_REQUEST);
        }
        UpdateWrapper<User> update = new UpdateWrapper<>();
        update.lambda().eq(User::getUserId, userId).set(User::getPhone, phone.isEmpty() ? null : phone);
        return userService.update(update)
                ? ResultUtils.success("联系方式已更新")
                : ResultUtils.error("保存失败");
    }

    /**
     * 我担任社长的社团（客户端用）
     *
     * @param userId 当前登录用户
     * @return [{memberId, teamId, teamName, phone}]
     */
    @GetMapping("/mine")
    public ResultVo mine(@RequestAttribute(value = "userId", required = false) Long userId) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        User user = userService.getById(userId);
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda().eq(Member::getUserId, userId).eq(Member::getRole, 2).eq(Member::getStatus, 1);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Member member : memberService.list(query)) {
            Team team = teamService.getById(member.getTeamId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("memberId", member.getId());
            row.put("teamId", member.getTeamId());
            row.put("teamName", team == null ? "已删除社团" : team.getName());
            row.put("phone", user == null ? null : user.getPhone());
            rows.add(row);
        }
        return ResultUtils.success("查询成功", rows);
    }

    /** member → 展示行（姓名、账号、班级、手机号、社团） */
    private Map<String, Object> toRow(Member member) {
        User user = member.getUserId() == null ? null : userService.getById(member.getUserId());
        Team team = member.getTeamId() == null ? null : teamService.getById(member.getTeamId());
        String className = null;
        if (user != null) {
            if (user.getRosterId() != null) {
                StudentRoster roster = studentRosterMapper.selectById(user.getRosterId());
                className = roster == null ? null : roster.getClassName();
            } else if (user.getUsername() != null && user.getUsername().startsWith("stu_")) {
                try {
                    StudentRoster roster = studentRosterMapper.selectById(
                            Long.parseLong(user.getUsername().substring(4)));
                    className = roster == null ? null : roster.getClassName();
                } catch (NumberFormatException ignore) {
                    // 非标准学生账号
                }
            }
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("memberId", member.getId());
        row.put("userId", member.getUserId());
        row.put("name", user == null ? null : user.getNickname());
        row.put("account", user == null ? null : user.getUsername());
        row.put("phone", user == null ? null : user.getPhone());
        row.put("className", className);
        row.put("teamId", member.getTeamId());
        row.put("teamName", team == null ? "已删除社团" : team.getName());
        row.put("joinTime", formatTime(member.getJoinTime()));
        return row;
    }

    /** 任职时间统一成 yyyy-MM-dd，避免前端在不同接口拿到两种格式 */
    private static String formatTime(java.util.Date time) {
        return time == null ? null : new java.text.SimpleDateFormat("yyyy-MM-dd").format(time);
    }

    private static Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
