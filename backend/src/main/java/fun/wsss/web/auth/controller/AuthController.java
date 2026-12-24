package fun.wsss.web.auth.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import fun.wsss.config.jwt.JwtUtils;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.auth.service.StudentBindService;
import fun.wsss.web.permission.PermissionCatalog;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.user.entity.LoginVO;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 认证控制器（本项目新增）
 *
 * <p><b>v1.8 身份识别改造</b>：学生登录从「身份证核验直接进」改为
 * 「身份证核验一次性绑定 + 手机号独立密码日常登录」。
 * <ul>
 *   <li>{@code POST /api/auth/student-bind}：班级 + 姓名 + 身份证号 + 手机号 + 自设密码，
 *       核对花名册通过后建号并绑定；</li>
 *   <li>{@code POST /api/auth/student-login}：手机号 + 密码登录；</li>
 *   <li>{@code POST /api/auth/student-verify}：仅核对身份不登录，
 *       用于「忘记密码」时确认身份后走重新绑定；</li>
 * </ul>
 * 身份证号只以 SHA-256 哈希参与匹配，日志与响应都不含明文。
 *
 * @author backend-dev（jxty-club-app 阶段2 / v1.8 身份识别改造）
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final StudentBindService studentBindService;
    private final UserService userService;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;
    private final fun.wsss.config.AppVersion appVersion;

    /** 微信登录配置（预留） */
    private final boolean wechatEnabled;
    private final String wechatAppid;
    private final String wechatSecret;

    public AuthController(StudentBindService studentBindService,
                          UserService userService,
                          JwtUtils jwtUtils,
                          PasswordEncoder passwordEncoder,
                          @org.springframework.beans.factory.annotation.Value("${wechat.enabled:false}") boolean wechatEnabled,
                          @org.springframework.beans.factory.annotation.Value("${wechat.appid:}") String wechatAppid,
                          @org.springframework.beans.factory.annotation.Value("${wechat.secret:}") String wechatSecret,
                          fun.wsss.config.AppVersion appVersion) {
        this.studentBindService = studentBindService;
        this.userService = userService;
        this.jwtUtils = jwtUtils;
        this.passwordEncoder = passwordEncoder;
        this.appVersion = appVersion;
        this.wechatEnabled = wechatEnabled;
        this.wechatAppid = wechatAppid;
        this.wechatSecret = wechatSecret;
    }

    /**
     * 学生绑定账号（首次登录 / 忘记密码后重新绑定）
     *
     * <p>用班级 + 姓名 + 身份证号核对花名册，核对通过才写入手机号与自设密码。
     * 身份证号泄露 alone 不足以登录 —— 还需要本人设定的密码。
     *
     * @param body {className, realName, idCard, phone, password}
     * @return 同 LoginVO 结构 + userKind=0
     */
    @PostMapping("/student-bind")
    public ResultVo studentBind(@RequestBody Map<String, String> body) {
        String className = body == null ? null : body.get("className");
        String realName = body == null ? null : body.get("realName");
        String idCard = body == null ? null : body.get("idCard");
        String phone = body == null ? null : body.get("phone");
        String password = body == null ? null : body.get("password");
        if (StringUtils.isEmpty(className) || StringUtils.isEmpty(realName) || StringUtils.isEmpty(idCard)) {
            return ResultUtils.error("班级、姓名、身份证号不能为空");
        }
        if (StringUtils.isEmpty(phone)) {
            return ResultUtils.error("请填写手机号");
        }
        if (!StudentBindService.isValidPhone(phone.trim())) {
            return ResultUtils.error("手机号格式不正确");
        }
        String passwordError = StudentBindService.checkPassword(password);
        if (passwordError != null) {
            return ResultUtils.error(passwordError);
        }

        StudentRoster roster = studentBindService.verifyIdentity(className.trim(), realName.trim(), idCard.trim());
        if (roster == null) {
            return ResultUtils.error("信息不匹配，请联系管理员核对花名册");
        }
        // v2.1.2 S-10：禁用账号在写库前直接拒绝，避免先覆盖密码/手机号再报禁用
        User existing = userService.lambdaQuery()
                .eq(User::getUsername, "stu_" + roster.getId())
                .last("LIMIT 1").one();
        if (existing != null && existing.getStatus() != null && existing.getStatus() == 0) {
            return ResultUtils.error("账号已被禁用", fun.wsss.status.StatusCode.FORBIDDEN);
        }
        // 手机号必须唯一对应一个账号，否则会出现「两个人的号共用一个手机号」
        User occupied = studentBindService.findAccountByPhone(phone.trim(), null);
        if (occupied != null) {
            return ResultUtils.error("该手机号已被使用，请换一个");
        }
        if (roster.getPhone() != null && !roster.getPhone().isBlank()
                && !roster.getPhone().equals(phone.trim())) {
            return ResultUtils.error("手机号与花名册登记的不一致，请联系管理员核对");
        }

        User user = studentBindService.bind(roster, phone.trim(), password);
        if (user.getStatus() != null && user.getStatus() == 0) {
            return ResultUtils.error("账号已被禁用");
        }
        return ResultUtils.success("绑定成功", buildLoginVO(user));
    }

    /**
     * 仅核对身份（不登录）：忘记密码时先证明身份，再走绑定接口重设密码
     *
     * @param body {className, realName, idCard}
     * @return {matched:true, bound:是否已绑定}
     */
    @PostMapping("/student-verify")
    public ResultVo studentVerify(@RequestBody Map<String, String> body) {
        String className = body == null ? null : body.get("className");
        String realName = body == null ? null : body.get("realName");
        String idCard = body == null ? null : body.get("idCard");
        if (StringUtils.isEmpty(className) || StringUtils.isEmpty(realName) || StringUtils.isEmpty(idCard)) {
            return ResultUtils.error("班级、姓名、身份证号不能为空");
        }
        StudentRoster roster = studentBindService.verifyIdentity(className.trim(), realName.trim(), idCard.trim());
        if (roster == null) {
            return ResultUtils.error("信息不匹配，请联系管理员核对花名册");
        }
        Map<String, Object> data = new HashMap<>();
        data.put("matched", true);
        data.put("bound", roster.getPhone() != null && !roster.getPhone().isBlank());
        return ResultUtils.success("核对通过", data);
    }

    /**
     * 学生登录（手机号 + 密码）
     *
     * @param body {phone, password}
     * @return 同 LoginVO 结构 + userKind=0
     */
    @PostMapping("/student-login")
    public ResultVo studentLogin(@RequestBody Map<String, String> body) {
        String phone = body == null ? null : body.get("phone");
        String password = body == null ? null : body.get("password");
        if (StringUtils.isEmpty(phone) || StringUtils.isEmpty(password)) {
            return ResultUtils.error("手机号和密码不能为空");
        }
        User user = studentBindService.findAccountByPhone(phone.trim(), null);
        if (user == null || user.getUserKind() == null || user.getUserKind() != UserKindUtils.KIND_STUDENT) {
            log.warn("学生登录失败 phone={} 原因=账号不存在或未绑定", maskPhone(phone));
            return ResultUtils.error("手机号或密码错误");
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            log.warn("学生登录失败 phone={} 原因=密码错误", maskPhone(phone));
            return ResultUtils.error("手机号或密码错误");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            log.warn("学生登录被拒 phone={} 原因=账号已禁用", maskPhone(phone));
            return ResultUtils.error("账号已被禁用");
        }
        log.info("学生登录成功 userId={} username={}", user.getUserId(), user.getUsername());
        return ResultUtils.success("登录成功", buildLoginVO(user));
    }

    /**
     * 手机号脱敏（日志不落完整号码）
     */
    private static String maskPhone(String phone) {
        if (phone == null) {
            return "***";
        }
        String p = phone.trim();
        return p.length() >= 7 ? p.substring(0, 3) + "****" + p.substring(p.length() - 4) : "***";
    }

    /**
     * 组装登录响应；mustChangePassword=1 时客户端要强制跳去改密页
     */
    private LoginVO buildLoginVO(User user) {
        String token = jwtUtils.generateToken(user.getUserId(), user.getUsername(), user.getIsAdmin());
        return new LoginVO(token, user.getUserId(), user.getUsername(), user.getNickname(),
                user.getIsAdmin(), UserKindUtils.resolve(user),
                PermissionCatalog.isSuper(user) ? 1 : 0, PermissionCatalog.loginPermissions(user),
                user.getMustChangePwd() == null ? 0 : user.getMustChangePwd(),
                user.getBindStatus() == null ? 0 : user.getBindStatus());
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
