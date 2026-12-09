package fun.wsss.web.admin.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.admin.entity.AdminAccountParm;
import fun.wsss.web.admin.entity.AdminAccountVO;
import fun.wsss.web.permission.AdminPermissionCache;
import fun.wsss.web.permission.PermissionCatalog;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 管理员账号管理（v1.2，仅超级管理员）
 *
 * <p>契约《v1.2-管理员权限契约》§2：超管可以创建/编辑/改密/启停/删除**普通管理员**，
 * 并为其勾选模块权限。超管账号本身不可被任何接口修改（含改密、禁用、删除、降权）。
 *
 * <p>权限校验在方法内统一走 {@link #requireSuper}，拦截器层还有一道
 * {@code /api/admin-account/** -> 仅超管} 的兜底，双保险。
 *
 * @author backend-dev（jxty-club-app 阶段3）
 */
@RestController
@RequestMapping("/api/admin-account")
public class AdminAccountController {

    /** 密码最短长度（契约 §2） */
    private static final int MIN_PASSWORD_LENGTH = 6;

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final AdminPermissionCache permissionCache;

    public AdminAccountController(UserService userService,
                                  PasswordEncoder passwordEncoder,
                                  AdminPermissionCache permissionCache) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.permissionCache = permissionCache;
    }

    /**
     * 管理员列表（含超管，按超管在前、建号先后排序）
     *
     * @param userId 当前登录用户（来自 token）
     * @return 管理员列表
     */
    @GetMapping("/list")
    public ResultVo list(@RequestAttribute("userId") Long userId) {
        ResultVo forbidden = requireSuper(userId);
        if (forbidden != null) {
            return forbidden;
        }
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda()
                .eq(User::getIsAdmin, 1)
                .orderByDesc(User::getIsSuper)
                .orderByAsc(User::getUserId);
        List<AdminAccountVO> list = new ArrayList<>();
        for (User user : userService.list(query)) {
            list.add(toVO(user));
        }
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 新建普通管理员
     *
     * @param parm   {username, password, realName, phone, permissions[]}
     * @param userId 当前登录用户（来自 token）
     * @return 结果
     */
    @PostMapping
    public ResultVo create(@RequestBody AdminAccountParm parm, @RequestAttribute("userId") Long userId) {
        ResultVo forbidden = requireSuper(userId);
        if (forbidden != null) {
            return forbidden;
        }
        String username = parm.getUsername() == null ? "" : parm.getUsername().trim();
        String password = parm.getPassword() == null ? "" : parm.getPassword();
        String realName = parm.getRealName() == null ? "" : parm.getRealName().trim();

        if (username.isEmpty() || password.isEmpty()) {
            return ResultUtils.error("用户名、密码不能为空", StatusCode.BAD_REQUEST);
        }
        // v1.13：管理员的「登录名」和「用户名」是同一个字段；姓名不再是必填项，
        // 未填时直接用用户名，列表与头像旁边显示的名字始终一致。
        if (realName.isEmpty()) {
            realName = username;
        }
        if (!username.matches("^[A-Za-z0-9_]{3,20}$")) {
            return ResultUtils.error("用户名只能包含 3-20 位字母、数字和下划线", StatusCode.BAD_REQUEST);
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            return ResultUtils.error("密码至少 " + MIN_PASSWORD_LENGTH + " 位", StatusCode.BAD_REQUEST);
        }

        // v1.10.2：账号按 (username, user_kind) 区分命名空间。
        // 教师与管理员是两套账号，同名的教师账号不再阻止建管理员；
        // 只有「同名管理员」才算重复。
        QueryWrapper<User> check = new QueryWrapper<>();
        check.lambda().eq(User::getUsername, username).eq(User::getUserKind, UserKindUtils.KIND_ADMIN);
        if (userService.count(check) > 0) {
            return ResultUtils.error("用户名「" + username + "」已有管理员账号，请换一个（如 "
                    + username + "_2）", StatusCode.BAD_REQUEST);
        }
        QueryWrapper<User> sameOtherKind = new QueryWrapper<>();
        sameOtherKind.lambda().eq(User::getUsername, username)
                .ne(User::getUserKind, UserKindUtils.KIND_ADMIN).last("LIMIT 1");
        boolean sameAsTeacherOrStudent = userService.getOne(sameOtherKind) != null;

        String permissions;
        try {
            permissions = normalizePermissions(parm.getPermissions());
        } catch (IllegalArgumentException e) {
            return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
        }

        User admin = new User();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setNickname(realName);
        admin.setPhone(parm.getPhone());
        admin.setSex("0");
        admin.setStatus(1);
        admin.setIsAdmin(1);
        admin.setIsSuper(0);
        admin.setUserKind(UserKindUtils.KIND_ADMIN);
        admin.setPermissions(permissions);
        admin.setCreateTime(new Date());
        if (!userService.save(admin)) {
            return ResultUtils.error("创建失败");
        }
        permissionCache.evict(admin.getUserId());
        return ResultUtils.success(sameAsTeacherOrStudent
                ? "创建成功（与同名教师/学生账号共存，互不影响）"
                : "创建成功", toVO(admin));
    }

    /**
     * 编辑普通管理员（姓名、手机号、权限、状态）
     *
     * @param id     管理员用户ID
     * @param parm   {realName?, phone?, permissions[]?, status?}
     * @param userId 当前登录用户（来自 token）
     * @return 结果
     */
    @PutMapping("/{id}")
    public ResultVo update(@PathVariable("id") Long id,
                           @RequestBody AdminAccountParm parm,
                           @RequestAttribute("userId") Long userId) {
        ResultVo forbidden = requireSuper(userId);
        if (forbidden != null) {
            return forbidden;
        }
        User target = userService.getById(id);
        ResultVo invalid = checkTarget(target);
        if (invalid != null) {
            return invalid;
        }
        if (parm.getStatus() != null && parm.getStatus() != 0 && parm.getStatus() != 1) {
            return ResultUtils.error("状态只能是 0 或 1", StatusCode.BAD_REQUEST);
        }

        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<>();
        update.eq(User::getUserId, id);
        if (StringUtils.isNotEmpty(parm.getRealName())) {
            update.set(User::getNickname, parm.getRealName().trim());
        }
        if (parm.getPhone() != null) {
            update.set(User::getPhone, parm.getPhone());
        }
        if (parm.getPermissions() != null) {
            String permissions;
            try {
                permissions = normalizePermissions(parm.getPermissions());
            } catch (IllegalArgumentException e) {
                return ResultUtils.error(e.getMessage(), StatusCode.BAD_REQUEST);
            }
            // 显式 set：全局 update-strategy=not_empty 会忽略空串（= 收回全部权限）
            update.set(User::getPermissions, permissions);
        }
        if (parm.getStatus() != null) {
            update.set(User::getStatus, parm.getStatus());
        }
        if (!userService.update(update)) {
            return ResultUtils.error("保存失败");
        }
        // 权限/状态可能变了，立刻失效缓存，保证同一个 token 下一个请求就生效
        permissionCache.evict(id);
        return ResultUtils.success("已保存");
    }

    /**
     * 重置密码
     *
     * @param id     管理员用户ID
     * @param body   {password}
     * @param userId 当前登录用户（来自 token）
     * @return 结果
     */
    @PutMapping("/{id}/password")
    public ResultVo resetPassword(@PathVariable("id") Long id,
                                  @RequestBody Map<String, String> body,
                                  @RequestAttribute("userId") Long userId) {
        ResultVo forbidden = requireSuper(userId);
        if (forbidden != null) {
            return forbidden;
        }
        User target = userService.getById(id);
        ResultVo invalid = checkTarget(target);
        if (invalid != null) {
            return invalid;
        }
        String password = body == null ? null : body.get("password");
        if (StringUtils.isEmpty(password)) {
            return ResultUtils.error("密码不能为空", StatusCode.BAD_REQUEST);
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            return ResultUtils.error("密码至少 " + MIN_PASSWORD_LENGTH + " 位", StatusCode.BAD_REQUEST);
        }
        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<>();
        update.eq(User::getUserId, id).set(User::getPassword, passwordEncoder.encode(password));
        return userService.update(update)
                ? ResultUtils.success("密码已重置")
                : ResultUtils.error("重置失败");
    }

    /**
     * 启用 / 禁用
     *
     * @param id     管理员用户ID
     * @param body   {status}：1-启用 0-禁用
     * @param userId 当前登录用户（来自 token）
     * @return 结果
     */
    @PutMapping("/{id}/status")
    public ResultVo changeStatus(@PathVariable("id") Long id,
                                 @RequestBody Map<String, Integer> body,
                                 @RequestAttribute("userId") Long userId) {
        ResultVo forbidden = requireSuper(userId);
        if (forbidden != null) {
            return forbidden;
        }
        User target = userService.getById(id);
        ResultVo invalid = checkTarget(target);
        if (invalid != null) {
            return invalid;
        }
        Integer status = body == null ? null : body.get("status");
        if (status == null || (status != 0 && status != 1)) {
            return ResultUtils.error("状态只能是 0 或 1", StatusCode.BAD_REQUEST);
        }
        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<>();
        update.eq(User::getUserId, id).set(User::getStatus, status);
        if (!userService.update(update)) {
            return ResultUtils.error("操作失败");
        }
        permissionCache.evict(id);
        return ResultUtils.success(status == 1 ? "已启用" : "已禁用");
    }

    /**
     * 删除（软删：status = 0，同时收回全部权限）
     *
     * @param id     管理员用户ID
     * @param userId 当前登录用户（来自 token）
     * @return 结果
     */
    @DeleteMapping("/{id}")
    public ResultVo delete(@PathVariable("id") Long id,
                           @RequestAttribute("userId") Long userId) {
        ResultVo forbidden = requireSuper(userId);
        if (forbidden != null) {
            return forbidden;
        }
        User target = userService.getById(id);
        ResultVo invalid = checkTarget(target);
        if (invalid != null) {
            return invalid;
        }
        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<>();
        update.eq(User::getUserId, id)
                .set(User::getStatus, 0)
                .set(User::getPermissions, "")
                .set(User::getIsAdmin, 0);
        if (!userService.update(update)) {
            return ResultUtils.error("删除失败");
        }
        permissionCache.evict(id);
        return ResultUtils.success("已删除");
    }

    /**
     * 可选权限清单（前端按 group 分组渲染，sensitive 项需自动勾上父模块）
     *
     * @param userId 当前登录用户（来自 token）
     * @return [{key,name,group,sensitive}]
     */
    @GetMapping("/permissions")
    public ResultVo permissions(@RequestAttribute("userId") Long userId) {
        ResultVo forbidden = requireSuper(userId);
        if (forbidden != null) {
            return forbidden;
        }
        return ResultUtils.success("查询成功", PermissionCatalog.items());
    }

    /**
     * 仅超管可调（契约 §2）
     *
     * @param userId 当前登录用户
     * @return 拒绝时返回 403，通过时返回 null
     */
    private ResultVo requireSuper(Long userId) {
        User current = userId == null ? null : userService.getById(userId);
        if (!PermissionCatalog.isSuper(current)) {
            return ResultUtils.error("仅超级管理员可管理管理员账号", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /**
     * 目标账号校验：必须存在、必须是管理员、且不能是超管
     *
     * @param target 目标账号
     * @return 拒绝时返回对应结果，通过时返回 null
     */
    private ResultVo checkTarget(User target) {
        if (target == null) {
            return ResultUtils.error("管理员不存在", StatusCode.NOT_FOUND);
        }
        if (PermissionCatalog.isSuper(target)) {
            return ResultUtils.error("不能修改超级管理员", StatusCode.FORBIDDEN);
        }
        if (target.getIsAdmin() == null || target.getIsAdmin() != 1) {
            return ResultUtils.error("目标账号不是管理员", StatusCode.BAD_REQUEST);
        }
        return null;
    }

    /**
     * 权限 key 白名单校验 + 规范化：敏感项自动补父模块，并按权限清单顺序输出
     *
     * @param permissions 入参权限列表
     * @return 逗号分隔的权限串（空列表返回 ""）
     * @throws IllegalArgumentException 出现未知 key 时抛出，message 为「权限项不存在」
     */
    private String normalizePermissions(List<String> permissions) {
        if (permissions == null || permissions.isEmpty()) {
            return "";
        }
        Set<String> accepted = new LinkedHashSet<>();
        for (String raw : permissions) {
            String key = raw == null ? "" : raw.trim();
            if (key.isEmpty()) {
                continue;
            }
            if (!PermissionCatalog.isValid(key)) {
                throw new IllegalArgumentException("权限项不存在");
            }
            accepted.add(key);
            String parent = PermissionCatalog.parentOf(key);
            if (parent != null) {
                accepted.add(parent);
            }
        }
        List<String> ordered = new ArrayList<>();
        for (PermissionCatalog.Item item : PermissionCatalog.items()) {
            if (accepted.contains(item.key())) {
                ordered.add(item.key());
            }
        }
        return PermissionCatalog.join(ordered);
    }

    private AdminAccountVO toVO(User user) {
        AdminAccountVO vo = new AdminAccountVO();
        vo.setId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getNickname());
        vo.setPhone(user.getPhone());
        vo.setIsSuper(PermissionCatalog.isSuper(user) ? 1 : 0);
        vo.setStatus(user.getStatus());
        vo.setPermissions(PermissionCatalog.loginPermissions(user));
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}
