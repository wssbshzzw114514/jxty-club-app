package fun.wsss.web.auth.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import fun.wsss.config.jwt.JwtUtils;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.permission.PermissionCatalog;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.roster.mapper.StudentRosterMapper;
import fun.wsss.web.roster.util.RosterUtils;
import fun.wsss.web.user.entity.LoginVO;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;

/**
 * 认证控制器（本项目新增）
 *
 * <p>学生核验登录：班级+姓名+身份证号哈希 与花名册（status=1）匹配后签发 JWT；
 * 首次登录自动创建 sys_user 账号（username=stu_{rosterId}，user_kind=0，随机 BCrypt 密码）。
 * 身份证号只以 SHA-256 哈希参与匹配，日志与响应都不含明文。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final StudentRosterMapper studentRosterMapper;
    private final UserService userService;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;
    private final fun.wsss.config.AppVersion appVersion;

    /** 微信登录配置（预留） */
    private final boolean wechatEnabled;
    private final String wechatAppid;
    private final String wechatSecret;

    public AuthController(StudentRosterMapper studentRosterMapper,
                          UserService userService,
                          JwtUtils jwtUtils,
                          PasswordEncoder passwordEncoder,
                          @org.springframework.beans.factory.annotation.Value("${wechat.enabled:false}") boolean wechatEnabled,
                          @org.springframework.beans.factory.annotation.Value("${wechat.appid:}") String wechatAppid,
                          @org.springframework.beans.factory.annotation.Value("${wechat.secret:}") String wechatSecret,
                          fun.wsss.config.AppVersion appVersion) {
        this.studentRosterMapper = studentRosterMapper;
        this.userService = userService;
        this.jwtUtils = jwtUtils;
        this.passwordEncoder = passwordEncoder;
        this.appVersion = appVersion;
        this.wechatEnabled = wechatEnabled;
        this.wechatAppid = wechatAppid;
        this.wechatSecret = wechatSecret;
    }

    /**
     * 学生核验登录
     *
     * @param body {className, realName, idCard}
     * @return 同 LoginVO 结构 + userKind=0
     */
    @PostMapping("/student-login")
    public ResultVo studentLogin(@RequestBody Map<String, String> body) {
        String className = body == null ? null : body.get("className");
        String realName = body == null ? null : body.get("realName");
        String idCard = body == null ? null : body.get("idCard");
        if (StringUtils.isEmpty(className) || StringUtils.isEmpty(realName) || StringUtils.isEmpty(idCard)) {
            return ResultUtils.error("班级、姓名、身份证号不能为空");
        }

        QueryWrapper<StudentRoster> query = new QueryWrapper<>();
        query.lambda()
                .eq(StudentRoster::getClassName, className.trim())
                .eq(StudentRoster::getRealName, realName.trim())
                .eq(StudentRoster::getIdCardHash, RosterUtils.hashIdCard(idCard.trim()))
                .eq(StudentRoster::getStatus, 1)
                .orderByDesc(StudentRoster::getSemester)
                .last("LIMIT 1");
        StudentRoster roster = studentRosterMapper.selectOne(query);
        if (roster == null) {
            return ResultUtils.error("信息不匹配，请联系管理员核对花名册");
        }

        User user = findOrCreateStudentUser(roster);
        if (user.getStatus() != null && user.getStatus() == 0) {
            return ResultUtils.error("账号已被禁用");
        }
        String token = jwtUtils.generateToken(user.getUserId(), user.getUsername(), user.getIsAdmin());
        LoginVO loginVO = new LoginVO(token, user.getUserId(), user.getUsername(), user.getNickname(),
                user.getIsAdmin(), UserKindUtils.resolve(user),
                PermissionCatalog.isSuper(user) ? 1 : 0, PermissionCatalog.loginPermissions(user));
        return ResultUtils.success("登录成功", loginVO);
    }

    /**
     * 首次登录自动建号：username 用花名册 ID 占位（stu_{rosterId}），
     * 密码随机 BCrypt（学生端只走核验登录，用不到密码；保留密码便于后台重置）。
     */
    private User findOrCreateStudentUser(StudentRoster roster) {
        String username = "stu_" + roster.getId();
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getUsername, username).last("LIMIT 1");
        User user = userService.getOne(query);
        if (user != null) {
            return user;
        }
        user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(randomPassword()));
        user.setNickname(roster.getRealName());
        user.setPhone(roster.getPhone());
        user.setSex("0");
        user.setStatus(1);
        user.setIsAdmin(0);
        user.setUserKind(UserKindUtils.KIND_STUDENT);
        userService.save(user);
        return user;
    }

    private String randomPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            sb.append(chars.charAt(RANDOM.nextInt(chars.length())));
        }
        return sb.toString();
    }

    /**
     * 登录页可用方式（微信需配置 appid/secret 并启用后才会返回 true）
     *
     * @return 可用方式
     */
    @GetMapping("/providers")
    public ResultVo providers() {
        Map<String, Object> data = new HashMap<>();
        boolean available = wechatEnabled
                && wechatAppid != null && !wechatAppid.isBlank()
                && wechatSecret != null && !wechatSecret.isBlank();
        data.put("wechat", available);
        // 客户端连上后可直接展示服务端版本，便于排查"是不是同一版"
        data.put("version", appVersion.version());
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 微信登录（预留）：未配置时返回明确提示；配置后可在此接入 code2Session 换取 openid。
     *
     * @param body {code}
     * @return 结果
     */
    @PostMapping("/wechat-login")
    public ResultVo wechatLogin(@RequestBody(required = false) Map<String, String> body) {
        boolean enabled = wechatEnabled
                && wechatAppid != null && !wechatAppid.isBlank()
                && wechatSecret != null && !wechatSecret.isBlank();
        if (!enabled) {
            return ResultUtils.error("微信登录未配置，请在服务端设置 WECHAT_APPID/WECHAT_SECRET 并启用");
        }
        String code = body == null ? null : body.get("code");
        if (code == null || code.isBlank()) {
            return ResultUtils.error("缺少微信登录 code");
        }
        // 预留接入点：调用微信 code2Session 获取 openid 后在此完成绑定/建号
        return ResultUtils.error("微信登录对接待接入 code2Session");
    }
}
