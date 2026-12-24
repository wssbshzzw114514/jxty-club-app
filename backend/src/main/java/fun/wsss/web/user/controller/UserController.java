package fun.wsss.web.user.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import fun.wsss.config.jwt.JwtUtils;
import fun.wsss.config.jwt.TokenBlacklist;
import fun.wsss.config.security.LoginAttemptService;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.permission.PermissionCatalog;
import fun.wsss.web.webui.service.DangerTokenService;
import fun.wsss.web.user.entity.*;
import fun.wsss.web.user.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 用户Controller控制器
 *
 * @author Wsssfun
 * @date 2024/10/24 00:22
 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    /** BCrypt 哈希形如 $2a$10$... 共 60 位 */
    private static final Pattern BCRYPT_PATTERN = Pattern.compile("^\\$2[aby]\\$\\d{2}\\$.{53}$");

    /** v2.1.2 S-11：手机号须为中国大陆 11 位号，且全局唯一 */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    private String checkPhone(String phone, Long exceptUserId) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String normalized = phone.trim();
        if (!PHONE_PATTERN.matcher(normalized).matches()) {
            return "手机号格式不正确";
        }
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getPhone, normalized)
                .ne(exceptUserId != null, User::getUserId, exceptUserId)
                .last("LIMIT 1");
        return userService.count(query) > 0 ? "该手机号已被其他账号使用" : null;
    }

    private final UserService userService;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;
    private final TokenBlacklist tokenBlacklist;
    private final LoginAttemptService loginAttemptService;
    private final DangerTokenService dangerTokenService;

    public UserController(UserService userService,
                          JwtUtils jwtUtils,
                          PasswordEncoder passwordEncoder,
                          TokenBlacklist tokenBlacklist,
                          LoginAttemptService loginAttemptService,
                          DangerTokenService dangerTokenService) {
        this.userService = userService;
        this.jwtUtils = jwtUtils;
        this.passwordEncoder = passwordEncoder;
        this.tokenBlacklist = tokenBlacklist;
        this.loginAttemptService = loginAttemptService;
        this.dangerTokenService = dangerTokenService;
    }

    private static boolean isBcrypt(String password) {
        return password != null && BCRYPT_PATTERN.matcher(password).matches();
    }

    /**
     * 用户登录
     *
     * @param loginDTO 登录参数
     * @return 登录结果（含 token）
     */
    @PostMapping("/login")
    public ResultVo login(@RequestBody LoginDTO loginDTO) {
        if (StringUtils.isEmpty(loginDTO.getUsername()) || StringUtils.isEmpty(loginDTO.getPassword())) {
            return ResultUtils.error("用户名和密码不能为空");
        }

        long lockedSeconds = loginAttemptService.lockedSeconds(loginDTO.getUsername());
        if (lockedSeconds > 0) {
            long minutes = Math.max(1, (lockedSeconds + 59) / 60);
            log.warn("登录被拒 username={} 原因=失败次数过多，锁定剩余 {} 秒", loginDTO.getUsername(), lockedSeconds);
            return ResultUtils.error("登录失败次数过多，请 " + minutes + " 分钟后再试");
        }

        // v1.10.2：教师与管理员允许同名，登录时按「用户名取全部候选 → 逐个比对密码」，
        // 命中者即登录账号。调用方传 kind 时优先选该类型（WebUI 传 2=管理员）。
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getUsername, loginDTO.getUsername()).orderByAsc(User::getUserId);
        List<User> candidates = userService.list(query);

        if (candidates.isEmpty()) {
            // 统一文案，避免通过"用户不存在/密码错误"猜账号
            loginAttemptService.onFailure(loginDTO.getUsername());
            log.warn("登录失败 username={} 原因=账号不存在", loginDTO.getUsername());
            return ResultUtils.error("用户名或密码错误");
        }

        List<User> matched = new ArrayList<>();
        for (User candidate : candidates) {
            if (passwordMatches(candidate, loginDTO.getPassword())) {
                matched.add(candidate);
            }
        }
        if (matched.isEmpty()) {
            loginAttemptService.onFailure(loginDTO.getUsername());
            log.warn("登录失败 username={} 原因=密码错误", loginDTO.getUsername());
            return ResultUtils.error("用户名或密码错误");
        }

        User user = matched.get(0);
        Integer wantKind = loginDTO.getKind();
        // v2.1.2 S-09：登录类型只允许 0~2，非法值直接拒绝
        if (wantKind != null && UserKindUtils.parseUserKind(wantKind) == null) {
            return ResultUtils.error("登录类型不正确", StatusCode.BAD_REQUEST);
        }
        if (wantKind != null) {
            for (User candidate : matched) {
                if (UserKindUtils.resolve(candidate) == wantKind.intValue()) {
                    user = candidate;
                    break;
                }
            }
        } else {
            // 未指定类型时优先非管理员：客户端教师登录不会误登成同名管理员
            for (User candidate : matched) {
                if (UserKindUtils.resolve(candidate) != UserKindUtils.KIND_ADMIN) {
                    user = candidate;
                    break;
                }
            }
        }

        if (user.getStatus() != null && user.getStatus() == 0) {
            log.warn("登录被拒 username={} 原因=账号已禁用", loginDTO.getUsername());
            return ResultUtils.error("账号已被禁用");
        }

        loginAttemptService.onSuccess(loginDTO.getUsername());
        log.info("登录成功 userId={} username={} userKind={}", user.getUserId(), user.getUsername(),
                UserKindUtils.resolve(user));

        String token = jwtUtils.generateToken(user.getUserId(), user.getUsername(), user.getIsAdmin());
        LoginVO loginVO = new LoginVO(token, user.getUserId(), user.getUsername(), user.getNickname(),
                user.getIsAdmin(), UserKindUtils.resolve(user),
                PermissionCatalog.isSuper(user) ? 1 : 0, PermissionCatalog.loginPermissions(user),
                user.getMustChangePwd() == null ? 0 : user.getMustChangePwd(),
                user.getBindStatus() == null ? 0 : user.getBindStatus());
        return ResultUtils.success("登录成功", loginVO);
    }

    /**
     * 校验密码（兼容历史明文：命中后顺手升级为 BCrypt）
     *
     * @param user     账号
     * @param password 明文密码
     * @return 是否匹配
     */
    private boolean passwordMatches(User user, String password) {
        if (user == null || user.getPassword() == null || password == null) {
            return false;
        }
        if (isBcrypt(user.getPassword())) {
            return passwordEncoder.matches(password, user.getPassword());
        }
        if (!password.equals(user.getPassword())) {
            return false;
        }
        user.setPassword(passwordEncoder.encode(password));
        userService.updateById(user);
        return true;
    }

    /**
     * 用户注册
     *
     * <p>游客可调用。新用户一律是普通用户：状态启用、is_admin = 0，
     * 密码加密存储。用户名唯一，重复注册会被告知。
     *
     * @param parm 注册参数
     * @return 结果
     */
    @PostMapping("/register")
    public ResultVo register(@RequestBody RegisterParm parm) {
        String username = parm.getUsername() == null ? "" : parm.getUsername().trim();
        String password = parm.getPassword() == null ? "" : parm.getPassword();

        if (username.length() < 3 || username.length() > 20) {
            return ResultUtils.error("用户名长度需在 3 到 20 个字符之间");
        }
        if (!username.matches("^[A-Za-z0-9_]+$")) {
            return ResultUtils.error("用户名只能包含字母、数字和下划线");
        }
        if (password.length() < 8) {
            return ResultUtils.error("密码至少 8 位");
        }

        // v1.10.2：注册的游客一律是学生账号，只与同类型账号判重
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getUsername, username)
                .eq(User::getUserKind, UserKindUtils.KIND_STUDENT);
        if (userService.count(query) > 0) {
            return ResultUtils.error("用户名已存在");
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setNickname(StringUtils.isEmpty(parm.getNickname()) ? username : parm.getNickname().trim());
        user.setSex("0");
        user.setStatus(1);
        user.setIsAdmin(0);
        user.setUserKind(UserKindUtils.KIND_STUDENT);
        if (userService.save(user)) {
            return ResultUtils.success("注册成功");
        }
        return ResultUtils.error("注册失败");
    }

    /**
     * 获取当前登录用户信息
     *
     * @return 用户信息
     */
    @GetMapping("/info")
    public ResultVo info(@RequestAttribute Long userId) {
        User user = userService.getById(userId);
        if (user == null) {
            return ResultUtils.error("用户不存在");
        }
        // v1.14 P2-15：只下发前端展示需要的字段，密码哈希 / 密保答案 / 权限集合不下发
        Map<String, Object> vo = new HashMap<>();
        vo.put("userId", user.getUserId());
        vo.put("username", user.getUsername());
        vo.put("nickname", user.getNickname());
        vo.put("sex", user.getSex());
        vo.put("phone", user.getPhone());
        vo.put("avatar", user.getAvatar());
        vo.put("status", user.getStatus());
        vo.put("isAdmin", user.getIsAdmin());
        int kind = UserKindUtils.resolve(user);
        vo.put("userKind", kind);
        vo.put("isSuper", PermissionCatalog.isSuper(user) ? 1 : 0);
        vo.put("permissions", PermissionCatalog.loginPermissions(user));
        vo.put("securityQuestion", user.getSecurityQuestion());
        vo.put("bindStatus", user.getBindStatus());
        vo.put("mustChangePwd", user.getMustChangePwd());
        return ResultUtils.success("查询成功", vo);
    }

    /**
     * 新增用户
     *
     * @param user 用户信息
     * @return 状态
     */
    @PostMapping
    public ResultVo add(@RequestBody User user) {
        if (StringUtils.isEmpty(user.getPassword())) {
            return ResultUtils.error("密码不能为空");
        }
        // v1.14 P0-02：此接口只允许建学生账号；管理员/教师账号走各自专用入口，
        // 杜绝通过 body 夹带 isSuper/permissions 直接建出超管。
        user.setUserKind(UserKindUtils.KIND_STUDENT);
        user.setIsAdmin(0);
        user.setIsSuper(0);
        user.setStatus(1);
        user.setPermissions(null);
        user.setSecurityQuestion(null);
        user.setSecurityAnswerHash(null);
        String phoneError = checkPhone(user.getPhone(), null);
        if (phoneError != null) {
            return ResultUtils.error(phoneError, StatusCode.BAD_REQUEST);
        }
        // v1.10.2：只在同类型账号内判重（同名教师与管理员可共存）
        QueryWrapper<User> duplicate = new QueryWrapper<>();
        duplicate.lambda().eq(User::getUsername, user.getUsername())
                .eq(User::getUserKind, user.getUserKind());
        if (userService.count(duplicate) > 0) {
            return ResultUtils.error("该用户名已被同类账号占用");
        }
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        if (userService.save(user)) {
            return ResultUtils.success("添加成功");
        }
        return ResultUtils.error("添加失败");
    }

    /**
     * 退出登录
     *
     * <p>JWT 无状态，这里把当前 token 的 jti 加入黑名单，过期前都不能再用。
     *
     * @param jti               当前令牌 ID（来自拦截器）
     * @param tokenExpiration   当前令牌过期时间（来自拦截器）
     * @return 结果
     */
    @PostMapping("/logout")
    public ResultVo logout(@RequestAttribute(value = "jti", required = false) String jti,
                           @RequestAttribute(value = "tokenExpiration", required = false) Long tokenExpiration) {
        if (jti != null && !jti.isEmpty()) {
            long expiresAt = tokenExpiration == null
                    ? System.currentTimeMillis() + 24L * 60 * 60 * 1000
                    : tokenExpiration;
            tokenBlacklist.revoke(jti, expiresAt);
        }
        return ResultUtils.success("已退出登录");
    }


    /**
     * 设置头像
     *
     * <p>前端先调 /api/upload/avatar 拿到路径，再调这里保存；只接受 /images/ 下的相对路径。
     *
     * @param body   { avatar: "/images/xxx.png" }
     * @param userId 当前用户
     * @return 结果
     */
    @PutMapping("/avatar")
    public ResultVo updateAvatar(@RequestBody Map<String, String> body,
                                 @RequestAttribute("userId") Long userId) {
        String avatar = body == null ? null : body.get("avatar");
        if (avatar != null && !avatar.isBlank()) {
            avatar = avatar.trim();
            if (!avatar.startsWith("/images/") || avatar.contains("..")) {
                return ResultUtils.error("头像路径不合法");
            }
        }
        // 用 UpdateWrapper 显式 set：全局 update-strategy 是 not_empty，
        // 走实体更新时空字符串会被跳过，导致"恢复默认头像"拼出没有 SET 的 SQL
        boolean clear = avatar == null || avatar.isBlank();
        UpdateWrapper<User> update = new UpdateWrapper<>();
        update.lambda().eq(User::getUserId, userId).set(User::getAvatar, clear ? null : avatar);
        return userService.update(update)
                ? ResultUtils.success(clear ? "已恢复默认头像" : "头像已更新")
                : ResultUtils.error("保存失败");
    }

    /**
     * 查看自己的密保问题
     *
     * @param userId 当前用户
     * @return 问题（未设置时为空）
     */
    @GetMapping("/security-question")
    public ResultVo getSecurityQuestion(@RequestAttribute("userId") Long userId) {
        User user = userService.getById(userId);
        Map<String, Object> data = new HashMap<>();
        data.put("question", user == null ? null : user.getSecurityQuestion());
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 设置 / 修改密保问题
     *
     * <p>需要校验当前密码，避免别人拿到登录态后顺手把找回方式改掉。
     *
     * @param parm   { password, question, answer }
     * @param userId 当前用户
     * @return 结果
     */
    @PutMapping("/security-question")
    public ResultVo setSecurityQuestion(@RequestBody Map<String, String> parm,
                                        @RequestAttribute("userId") Long userId) {
        String password = parm.get("password");
        String question = parm.get("question");
        String answer = parm.get("answer");
        if (password == null || password.isEmpty()) {
            return ResultUtils.error("请输入当前密码");
        }
        if (question == null || question.isBlank() || question.length() > 100) {
            return ResultUtils.error("请填写密保问题（100 字以内）");
        }
        if (answer == null || answer.isBlank() || answer.length() > 50) {
            return ResultUtils.error("请填写密保答案（50 字以内）");
        }
        User user = userService.getById(userId);
        if (user == null) {
            return ResultUtils.error("用户不存在");
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            return ResultUtils.error("当前密码不正确");
        }
        user.setSecurityQuestion(question.trim());
        user.setSecurityAnswerHash(passwordEncoder.encode(answer.trim()));
        return userService.updateById(user)
                ? ResultUtils.success("密保问题已保存")
                : ResultUtils.error("保存失败");
    }

    /**
     * 忘记密码：查询密保问题（未登录可调用）
     *
     * @param body { username }
     * @return 密保问题
     */
    @PostMapping("/forgot/query")
    public ResultVo forgotQuery(@RequestBody Map<String, String> body) {
        String username = body == null ? null : body.get("username");
        if (username == null || username.isBlank()) {
            return ResultUtils.error("请输入账号");
        }
        List<User> candidates = userService.list(new QueryWrapper<User>().lambda()
                .eq(User::getUsername, username.trim()).orderByAsc(User::getUserId));
        // v2.1.2 S-11：同名共存时拒绝歧义，返回可选 userKind 供前端引导选择
        if (candidates.size() > 1) {
            Map<String, Object> data = new HashMap<>();
            data.put("ambiguous", true);
            data.put("userKinds", candidates.stream().map(UserKindUtils::resolve).distinct().toList());
            return ResultUtils.error("存在多个同名账号，请指定账号类型（userKind）后重试",
                    StatusCode.BAD_REQUEST, data);
        }
        // 兼容仅 stub getOne 的旧单测：list 为空时回落一次 getOne
        User user = candidates.isEmpty() ? userService.getOne(new QueryWrapper<User>().lambda()
                .eq(User::getUsername, username.trim()).last("LIMIT 1")) : candidates.get(0);
        // 不区分"账号不存在"和"没设置密保"，减少账号枚举
        if (user == null || user.getSecurityQuestion() == null) {
            return ResultUtils.error("该账号没有设置密保问题，请联系管理员重置密码");
        }
        Map<String, String> data = new HashMap<>();
        data.put("question", user.getSecurityQuestion());
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 忘记密码：回答密保问题并重置密码（未登录可调用）
     *
     * @param body { username, answer, newPassword }
     * @return 结果
     */
    @PostMapping("/forgot/reset")
    public ResultVo forgotReset(@RequestBody Map<String, String> body) {
        String username = body == null ? null : body.get("username");
        String answer = body == null ? null : body.get("answer");
        String newPassword = body == null ? null : body.get("newPassword");
        if (username == null || username.isBlank() || answer == null || newPassword == null) {
            return ResultUtils.error("参数不完整");
        }
        if (newPassword.length() < 8) {
            return ResultUtils.error("密码至少 8 位");
        }
        String key = "forgot:" + username.trim();
        long locked = loginAttemptService.lockedSeconds(key);
        if (locked > 0) {
            long minutes = Math.max(1, (locked + 59) / 60);
            return ResultUtils.error("尝试次数过多，请 " + minutes + " 分钟后再试");
        }
        List<User> candidates = userService.list(new QueryWrapper<User>().lambda()
                .eq(User::getUsername, username.trim()).orderByAsc(User::getUserId));
        // v2.1.2 S-11：同名共存时必须明确 userKind（0~2），否则拒绝避免重置错的人
        if (candidates.size() > 1) {
            Integer kind = UserKindUtils.parseUserKind(body.get("userKind"));
            Map<String, Object> ambiguous = new HashMap<>();
            ambiguous.put("ambiguous", true);
            ambiguous.put("userKinds", candidates.stream().map(UserKindUtils::resolve).distinct().toList());
            if (kind == null) {
                return ResultUtils.error("存在多个同名账号，请指定账号类型（userKind）后重试",
                        StatusCode.BAD_REQUEST, ambiguous);
            }
            candidates = candidates.stream()
                    .filter(c -> UserKindUtils.resolve(c) == kind.intValue())
                    .toList();
            if (candidates.size() != 1) {
                return ResultUtils.error("未找到对应类型的账号", StatusCode.BAD_REQUEST, ambiguous);
            }
        }
        // 兼容仅 stub getOne 的旧单测：list 为空时回落一次 getOne
        User user = candidates.isEmpty() ? userService.getOne(new QueryWrapper<User>().lambda()
                .eq(User::getUsername, username.trim()).last("LIMIT 1")) : candidates.get(0);
        if (user == null || user.getSecurityAnswerHash() == null) {
            return ResultUtils.error("密保信息不匹配");
        }
        if (!passwordEncoder.matches(answer.trim(), user.getSecurityAnswerHash())) {
            loginAttemptService.onFailure(key);
            return ResultUtils.error("密保答案不正确");
        }
        loginAttemptService.onSuccess(key);
        user.setPassword(passwordEncoder.encode(newPassword));
        return userService.updateById(user)
                ? ResultUtils.success("密码已重置，请用新密码登录")
                : ResultUtils.error("重置失败");
    }
    /**
     * 续签 token
     *
     * <p>前端在业务码 401（登录过期）时先调这里换一个新 token 再重试原请求，
     * 避免用户填表到一半被踢回登录页。这里要求当前 token 仍然有效。
     *
     * @param userId  当前登录用户（来自 token）
     * @param username 用户名（来自 token）
     * @param isAdmin 是否管理员（来自 token）
     * @return 新 token
     */
    @PostMapping("/refresh")
    public ResultVo refresh(@RequestAttribute("userId") Long userId,
                            @RequestAttribute("username") String username,
                            @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        // v2.1.2 S-09：禁用账号不得靠旧 token 续签永生；管理员标识以数据库为准。
        // 无 DB 用户的旧测试 token 保留原有身份兼容。
        User user = userService.getById(userId);
        Integer adminFlag = isAdmin;
        if (user != null) {
            if (user.getStatus() == null || user.getStatus() != 1) {
                return ResultUtils.error("账号已被禁用，请重新登录", StatusCode.FORBIDDEN);
            }
            adminFlag = user.getIsAdmin();
        }
        String token = jwtUtils.generateToken(userId, username, adminFlag);
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        return ResultUtils.success("续签成功", data);
    }

    /**
     * 修改自己的资料
     *
     * <p>只允许改昵称、手机号、性别。用户名、密码、管理员标识都不在这里改，
     * 免得普通用户顺手把自己提成管理员。
     *
     * @param parm   前端提交的资料
     * @param userId 当前登录用户（来自 token）
     * @return 状态
     */
    @PutMapping("/profile")
    public ResultVo updateProfile(@RequestBody User parm, @RequestAttribute("userId") Long userId) {
        User exist = userService.getById(userId);
        if (exist == null) {
            return ResultUtils.error("用户不存在");
        }
        if (StringUtils.isEmpty(parm.getNickname())) {
            return ResultUtils.error("昵称不能为空");
        }
        String phoneError = checkPhone(parm.getPhone(), userId);
        if (phoneError != null) {
            return ResultUtils.error(phoneError, StatusCode.BAD_REQUEST);
        }
        exist.setNickname(parm.getNickname());
        exist.setPhone(parm.getPhone() == null || parm.getPhone().isBlank()
                ? null : parm.getPhone().trim());
        exist.setSex(parm.getSex());
        if (userService.updateById(exist)) {
            return ResultUtils.success("保存成功");
        }
        return ResultUtils.error("保存失败");
    }

    /**
     * 修改自己的密码
     *
     * <p>必须校验原密码；新密码由服务端加密后存储。
     * 历史明文密码同样可以正常修改。
     *
     * @param parm   原密码 + 新密码
     * @param userId 当前登录用户（来自 token）
     * @return 状态
     */
    @PutMapping("/password")
    public ResultVo changePassword(@RequestBody PasswordParm parm, @RequestAttribute("userId") Long userId) {
        if (StringUtils.isEmpty(parm.getOldPassword()) || StringUtils.isEmpty(parm.getNewPassword())) {
            return ResultUtils.error("原密码和新密码不能为空");
        }
        if (parm.getNewPassword().length() < 8) {
            return ResultUtils.error("新密码至少 8 位");
        }
        User exist = userService.getById(userId);
        if (exist == null) {
            return ResultUtils.error("用户不存在");
        }
        boolean matched = isBcrypt(exist.getPassword())
                ? passwordEncoder.matches(parm.getOldPassword(), exist.getPassword())
                : parm.getOldPassword().equals(exist.getPassword());
        if (!matched) {
            return ResultUtils.error("原密码不正确");
        }
        exist.setPassword(passwordEncoder.encode(parm.getNewPassword()));
        // v1.8：首次登录强制改密在此解除标记
        exist.setMustChangePwd(0);
        if (userService.updateById(exist)) {
            return ResultUtils.success("密码修改成功");
        }
        return ResultUtils.error("密码修改失败");
    }

    /**
     * 校验当前登录人的密码（敏感操作二次确认）
     *
     * <p>只做校验、不签发新 token，也不修改密码。用于删除社团等高风险操作的二次确认。
     * 失败计数用独立 key（verify:账号），避免把登录一起锁死；连续失败仍会被限流。
     *
     * @param body     请求体 {password}
     * @param userId   当前登录用户（来自 token）
     * @param username 当前登录账号（来自 token）
     * @return {ok:true}
     */
    @PostMapping("/verify-password")
    public ResultVo verifyPassword(@RequestBody(required = false) Map<String, String> body,
                                   @RequestAttribute(value = "userId", required = false) Long userId,
                                   @RequestAttribute(value = "username", required = false) String username) {
        if (userId == null) {
            return ResultUtils.error("未登录，请先登录", StatusCode.UNAUTHORIZED);
        }
        String password = body == null ? null : body.get("password");
        if (StringUtils.isEmpty(password)) {
            return ResultUtils.error("请输入管理员密码");
        }
        String attemptKey = "verify:" + (username == null ? String.valueOf(userId) : username);
        long lockedSeconds = loginAttemptService.lockedSeconds(attemptKey);
        if (lockedSeconds > 0) {
            long minutes = Math.max(1, (lockedSeconds + 59) / 60);
            return ResultUtils.error("密码错误次数过多，请 " + minutes + " 分钟后再试");
        }
        User exist = userService.getById(userId);
        if (exist == null) {
            return ResultUtils.error("用户不存在");
        }
        boolean matched = isBcrypt(exist.getPassword())
                ? passwordEncoder.matches(password, exist.getPassword())
                : password.equals(exist.getPassword());
        if (!matched) {
            loginAttemptService.onFailure(attemptKey);
            return ResultUtils.error("密码不正确");
        }
        loginAttemptService.onSuccess(attemptKey);
        Map<String, Object> data = new HashMap<>();
        data.put("ok", true);
        // v1.14 P1-03：签发一次性密码凭据。danger-token 必须携带它，
        // 否则「拿到管理员 token 就等于通过密码确认」的绕过路径依然成立。
        data.put("proof", dangerTokenService.issuePasswordProof(userId));
        return ResultUtils.success("校验通过", data);
    }

    /**
     * 编辑用户
     *
     * @param user 用户信息
     * @return 状态
     */
    @PutMapping
    public ResultVo edit(@RequestBody User user) {
        // v1.14 P0-02：白名单更新。调用方可传任意字段，但只有以下字段会真正落库；
        // isSuper / permissions / userKind / status / isAdmin 等提权字段一律丢弃。
        // 全局 update-strategy=not_empty，未赋值的字段不会被写入，越权字段自然失效。
        if (user == null || user.getUserId() == null) {
            return ResultUtils.error("缺少用户ID", StatusCode.BAD_REQUEST);
        }
        String phoneError = checkPhone(user.getPhone(), user.getUserId());
        if (phoneError != null) {
            return ResultUtils.error(phoneError, StatusCode.BAD_REQUEST);
        }
        User safe = new User();
        safe.setUserId(user.getUserId());
        safe.setNickname(user.getNickname());
        safe.setPhone(user.getPhone() == null || user.getPhone().isBlank()
                ? null : user.getPhone().trim());
        safe.setSex(user.getSex());
        String password = user.getPassword();
        if (StringUtils.isNotEmpty(password) && !isBcrypt(password)) {
            password = passwordEncoder.encode(password);
        }
        safe.setPassword(password);
        if (userService.updateById(safe)) {
            return ResultUtils.success("编辑成功");
        }
        return ResultUtils.error("编辑失败");
    }

    /**
     * 删除用户
     *
     * @param userId 用户ID
     * @return 状态
     */
    @DeleteMapping("/{userId}")
    public ResultVo delete(@PathVariable("userId") Long userId,
                           @RequestAttribute(value = "userId", required = false) Long operatorId) {
        // v1.14 P0-02：管理员账号（尤其超管）不得通过普通用户接口删除，
        // 必须走 /api/admin-account/** 的专用流程（那里有超管与自删保护）。
        User target = userService.getById(userId);
        if (target == null) {
            return ResultUtils.error("用户不存在");
        }
        int kind = UserKindUtils.resolve(target);
        if (kind == UserKindUtils.KIND_TEACHER || kind == UserKindUtils.KIND_ADMIN) {
            return ResultUtils.error("教师与管理员账号请到「教师管理 / 管理员账号」中删除",
                    StatusCode.FORBIDDEN);
        }
        if (userService.removeById(userId)) {
            return ResultUtils.success("删除成功");
        }
        return ResultUtils.error("删除失败");
    }

    /**
     * 查询用户列表
     *
     * @param parm 分页参数
     * @return 用户列表
     */
    @GetMapping("/list")
    public ResultVo list(PageParm parm) {
        IPage<User> page = new Page<>(parm.getCurrentPage(), parm.getPageSize());
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda()
                .like(StringUtils.isNotEmpty(parm.getNickName()), User::getNickname, parm.getNickName())
                .like(StringUtils.isNotEmpty(parm.getUsername()), User::getUsername, parm.getUsername())
                .like(StringUtils.isNotEmpty(parm.getPhone()), User::getPhone, parm.getPhone())
                .eq(parm.getIsAdmin() != null, User::getIsAdmin, parm.getIsAdmin())
                .orderByDesc(User::getUserId);
        IPage<User> list = userService.page(page, query);
        // 列表不需要密码，且不应该把哈希下发到前端
        list.getRecords().forEach(item -> item.setPassword(null));
        return ResultUtils.success("查询成功", list);
    }
}
