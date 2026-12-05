package fun.wsss.web.teacher.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.member.entity.Member;
import fun.wsss.web.member.service.MemberService;
import fun.wsss.web.team.service.TeamService;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.Map;

/**
 * 教师管理控制器（管理员）
 *
 * <p>教师是 user_kind=1 的 sys_user 账号；绑定社团即在 member 表插 role=3（指导教师）
 * 的 status=1 记录，指导教师与社长完全同权（见 PermissionService）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/teacher")
public class TeacherController {

    private final UserService userService;
    private final MemberService memberService;
    private final TeamService teamService;
    private final PasswordEncoder passwordEncoder;

    public TeacherController(UserService userService,
                             MemberService memberService,
                             TeamService teamService,
                             PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.memberService = memberService;
        this.teamService = teamService;
        this.passwordEncoder = passwordEncoder;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /**
     * 创建教师账号
     *
     * @param body    {username, password, realName, phone}
     * @param isAdmin 是否管理员（来自 token）
     * @return 结果
     */
    @PostMapping
    public ResultVo create(@RequestBody Map<String, String> body,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String username = body == null ? null : body.get("username");
        String password = body == null ? null : body.get("password");
        String realName = body == null ? null : body.get("realName");
        String phone = body == null ? null : body.get("phone");
        if (StringUtils.isEmpty(username) || StringUtils.isEmpty(password) || StringUtils.isEmpty(realName)) {
            return ResultUtils.error("用户名、初始密码、姓名不能为空");
        }
        if (!username.matches("^[A-Za-z0-9_]{3,20}$")) {
            return ResultUtils.error("用户名只能包含 3-20 位字母、数字和下划线");
        }
        if (password.length() < 8) {
            return ResultUtils.error("初始密码至少 8 位");
        }
        // v1.10.2：教师与管理员是两套账号，(username, user_kind) 才是唯一键。
        // 同名管理员不再阻止建教师。
        QueryWrapper<User> check = new QueryWrapper<>();
        check.lambda().eq(User::getUsername, username.trim())
                .eq(User::getUserKind, UserKindUtils.KIND_TEACHER);
        if (userService.count(check) > 0) {
            return ResultUtils.error("用户名「" + username.trim() + "」已有教师账号，请换一个");
        }
        QueryWrapper<User> sameOtherKind = new QueryWrapper<>();
        sameOtherKind.lambda().eq(User::getUsername, username.trim())
                .ne(User::getUserKind, UserKindUtils.KIND_TEACHER).last("LIMIT 1");
        boolean sameAsAdmin = userService.getOne(sameOtherKind) != null;

        User teacher = new User();
        teacher.setUsername(username.trim());
        teacher.setPassword(passwordEncoder.encode(password));
        teacher.setNickname(realName.trim());
        teacher.setPhone(phone);
        teacher.setSex("0");
        teacher.setStatus(1);
        teacher.setIsAdmin(0);
        teacher.setUserKind(UserKindUtils.KIND_TEACHER);
        return userService.save(teacher)
                ? ResultUtils.success(sameAsAdmin
                        ? "创建成功（与同名管理员账号共存，互不影响）"
                        : "创建成功")
                : ResultUtils.error("创建失败");
    }

    /**
     * 教师列表（分页）
     *
     * @param currentPage 页码
     * @param pageSize    每页条数
     * @param nickName    姓名筛选
     * @param isAdmin     是否管理员（来自 token）
     * @return 分页结果
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(defaultValue = "1") Integer currentPage,
                         @RequestParam(defaultValue = "10") Integer pageSize,
                         @RequestParam(required = false) String nickName,
                         @RequestParam(required = false) String keyword,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Page<User> page = new Page<>(currentPage, pageSize);
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda()
                .eq(User::getUserKind, UserKindUtils.KIND_TEACHER)
                .eq(User::getStatus, 1)
                .like(StringUtils.isNotEmpty(nickName), User::getNickname, nickName)
                .orderByDesc(User::getUserId);
        // 统一关键字模糊搜索（v1.8）：姓名 / 账号 / 手机号 任一命中
        if (StringUtils.isNotEmpty(keyword)) {
            String kw = keyword.trim();
            query.lambda().and(w -> w.like(User::getNickname, kw)
                    .or().like(User::getUsername, kw)
                    .or().like(User::getPhone, kw));
        }
        IPage<User> list = userService.page(page, query);
        list.getRecords().forEach(item -> item.setPassword(null));
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 编辑教师信息（姓名、手机号；可选重置密码）
     *
     * @param id      教师用户ID
     * @param body    {realName?, phone?, password?}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PutMapping("/{id}")
    public ResultVo update(@PathVariable("id") Long id,
                           @RequestBody Map<String, String> body,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        User teacher = userService.getById(id);
        if (teacher == null || UserKindUtils.resolve(teacher) != UserKindUtils.KIND_TEACHER) {
            return ResultUtils.error("教师不存在");
        }
        String realName = body == null ? null : body.get("realName");
        String phone = body == null ? null : body.get("phone");
        String password = body == null ? null : body.get("password");
        UpdateWrapper<User> update = new UpdateWrapper<>();
        update.lambda().eq(User::getUserId, id);
        boolean changed = false;
        if (realName != null && !realName.isBlank()) {
            update.lambda().set(User::getNickname, realName.trim());
            changed = true;
        }
        if (phone != null) {
            update.lambda().set(User::getPhone, phone.trim());
            changed = true;
        }
        if (password != null && !password.isBlank()) {
            if (password.length() < 8) {
                return ResultUtils.error("密码至少 8 位");
            }
            update.lambda().set(User::getPassword, passwordEncoder.encode(password));
            changed = true;
        }
        if (!changed) {
            return ResultUtils.error("没有需要修改的内容");
        }
        return userService.update(update)
                ? ResultUtils.success("已保存")
                : ResultUtils.error("保存失败");
    }

    /**
     * 删除教师（逻辑删除：status=0、user_kind 保留；同时解绑其全部指导教师关系）
     *
     * @param id      教师用户ID
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @DeleteMapping("/{id}")
    public ResultVo delete(@PathVariable("id") Long id,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        User teacher = userService.getById(id);
        if (teacher == null || UserKindUtils.resolve(teacher) != UserKindUtils.KIND_TEACHER) {
            return ResultUtils.error("教师不存在");
        }
        UpdateWrapper<User> update = new UpdateWrapper<>();
        update.lambda().eq(User::getUserId, id).set(User::getStatus, 0);
        userService.update(update);
        // 解绑全部指导教师关系
        UpdateWrapper<Member> unbind = new UpdateWrapper<>();
        unbind.lambda()
                .eq(Member::getUserId, id)
                .eq(Member::getRole, 3)
                .eq(Member::getStatus, 1)
                .set(Member::getStatus, 0);
        memberService.update(unbind);
        return ResultUtils.success("已删除");
    }

    /**
     * 批量删除教师
     *
     * @param body    {ids: [userId...]}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PostMapping("/batch-delete")
    public ResultVo batchDelete(@RequestBody Map<String, java.util.List<Integer>> body,
                                @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        java.util.List<Integer> ids = body == null ? null : body.get("ids");
        if (ids == null || ids.isEmpty()) {
            return ResultUtils.error("请选择要删除的教师");
        }
        int deleted = 0;
        for (Integer rawId : ids) {
            if (rawId == null) {
                continue;
            }
            Long id = rawId.longValue();
            User teacher = userService.getById(id);
            if (teacher == null || UserKindUtils.resolve(teacher) != UserKindUtils.KIND_TEACHER) {
                continue;
            }
            UpdateWrapper<User> update = new UpdateWrapper<>();
            update.lambda().eq(User::getUserId, id).set(User::getStatus, 0);
            userService.update(update);
            UpdateWrapper<Member> unbind = new UpdateWrapper<>();
            unbind.lambda()
                    .eq(Member::getUserId, id)
                    .eq(Member::getRole, 3)
                    .eq(Member::getStatus, 1)
                    .set(Member::getStatus, 0);
            memberService.update(unbind);
            deleted++;
        }
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("deleted", deleted);
        return ResultUtils.success("已删除 " + deleted + " 位教师", data);
    }

    /**
     * 教师已绑定的社团（v1.10，用于绑定弹窗回显）
     *
     * <p>原实现只有一个下拉且不改默认值，绑过社团后再打开总是停在下拉第一项（吉他社），
     * 看起来像「绑定被改回了吉他社」。现在前端按这个接口回显全部已绑定社团。
     *
     * @param id      教师用户ID
     * @param isAdmin 是否管理员
     * @return [{teamId, teamName, memberId}]
     */
    @GetMapping("/{id}/teams")
    public ResultVo teams(@PathVariable("id") Long id,
                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        QueryWrapper<Member> query = new QueryWrapper<>();
        query.lambda()
                .eq(Member::getUserId, id)
                .eq(Member::getRole, 3)
                .eq(Member::getStatus, 1)
                .orderByAsc(Member::getTeamId);
        java.util.List<Map<String, Object>> rows = new java.util.ArrayList<>();
        for (Member member : memberService.list(query)) {
            fun.wsss.web.team.entity.Team team = teamService.getById(member.getTeamId());
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("memberId", member.getId());
            row.put("teamId", member.getTeamId());
            row.put("teamName", team == null ? "已删除社团" : team.getName());
            rows.add(row);
        }
        return ResultUtils.success("查询成功", rows);
    }

    /**
     * 批量设置教师绑定的社团（v1.10，替换式）
     *
     * <p>一个教师可以同时指导多个社团。传空数组表示解绑全部。
     * 已存在的绑定保留，新增的插入，不在列表里的置为退出（status=0）。
     *
     * @param id      教师用户ID
     * @param body    {teamIds:[1,2,3]}
     * @param isAdmin 是否管理员
     * @return {bound, added, removed}
     */
    @PutMapping("/{id}/bind-teams")
    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public ResultVo bindTeams(@PathVariable("id") Long id,
                              @RequestBody Map<String, Object> body,
                              @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        User teacher = userService.getById(id);
        if (teacher == null || UserKindUtils.resolve(teacher) != UserKindUtils.KIND_TEACHER) {
            return ResultUtils.error("教师不存在");
        }
        java.util.Set<Long> wanted = new java.util.LinkedHashSet<>();
        Object raw = body == null ? null : body.get("teamIds");
        if (raw instanceof java.util.List) {
            for (Object item : (java.util.List<?>) raw) {
                Long teamId = parseLong(item);
                if (teamId != null) {
                    wanted.add(teamId);
                }
            }
        }
        for (Long teamId : wanted) {
            if (teamService.getById(teamId) == null) {
                return ResultUtils.error("社团不存在：" + teamId);
            }
        }

        QueryWrapper<Member> existingQuery = new QueryWrapper<>();
        existingQuery.lambda()
                .eq(Member::getUserId, id)
                .eq(Member::getRole, 3)
                .eq(Member::getStatus, 1);
        java.util.Map<Long, Member> existing = new java.util.LinkedHashMap<>();
        for (Member member : memberService.list(existingQuery)) {
            existing.put(member.getTeamId(), member);
        }

        int added = 0;
        int removed = 0;
        for (Long teamId : wanted) {
            if (existing.containsKey(teamId)) {
                continue;
            }
            Member member = new Member();
            member.setUserId(id);
            member.setTeamId(teamId);
            member.setRole(3);
            member.setStatus(1);
            member.setJoinTime(new Date());
            memberService.save(member);
            added++;
        }
        for (java.util.Map.Entry<Long, Member> entry : existing.entrySet()) {
            if (wanted.contains(entry.getKey())) {
                continue;
            }
            UpdateWrapper<Member> unbind = new UpdateWrapper<>();
            unbind.lambda().eq(Member::getId, entry.getValue().getId()).set(Member::getStatus, 0);
            memberService.update(unbind);
            removed++;
        }
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("bound", wanted.size());
        data.put("added", added);
        data.put("removed", removed);
        return ResultUtils.success("已保存绑定关系", data);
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

    /**
     * 绑定指导教师到社团（member 表 role=3, status=1）
     *
     * @param id      教师用户ID
     * @param body    {teamId}
     * @param isAdmin 是否管理员（来自 token）
     * @return 结果
     */
    @PutMapping("/{id}/bind-team")
    public ResultVo bindTeam(@PathVariable("id") Long id,
                             @RequestBody Map<String, Long> body,
                             @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Long teamId = body == null ? null : body.get("teamId");
        if (teamId == null || teamService.getById(teamId) == null) {
            return ResultUtils.error("社团不存在");
        }
        User teacher = userService.getById(id);
        if (teacher == null || UserKindUtils.resolve(teacher) != UserKindUtils.KIND_TEACHER) {
            return ResultUtils.error("教师不存在");
        }
        QueryWrapper<Member> check = new QueryWrapper<>();
        check.lambda()
                .eq(Member::getUserId, id)
                .eq(Member::getTeamId, teamId)
                .eq(Member::getStatus, 1);
        if (memberService.count(check) > 0) {
            return ResultUtils.error("该教师已在此社团中");
        }

        Member member = new Member();
        member.setUserId(id);
        member.setTeamId(teamId);
        member.setRole(3);
        member.setStatus(1);
        member.setJoinTime(new Date());
        return memberService.save(member)
                ? ResultUtils.success("绑定成功")
                : ResultUtils.error("绑定失败");
    }

    /**
     * 解绑指导教师与社团（逻辑退出）
     *
     * @param id      教师用户ID
     * @param body    {teamId}
     * @param isAdmin 是否管理员（来自 token）
     * @return 结果
     */
    @PutMapping("/{id}/unbind-team")
    public ResultVo unbindTeam(@PathVariable("id") Long id,
                               @RequestBody Map<String, Long> body,
                               @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Long teamId = body == null ? null : body.get("teamId");
        if (teamId == null) {
            return ResultUtils.error("社团ID不能为空");
        }
        UpdateWrapper<Member> update = new UpdateWrapper<>();
        update.lambda()
                .eq(Member::getUserId, id)
                .eq(Member::getTeamId, teamId)
                .eq(Member::getRole, 3)
                .eq(Member::getStatus, 1)
                .set(Member::getStatus, 0);
        return memberService.update(update)
                ? ResultUtils.success("已解绑")
                : ResultUtils.error("解绑失败，绑定关系不存在");
    }
}
