package fun.wsss.config.security;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * v2.1.3 P0-01：首启安全检查
 *
 * <p>1) 检测到仍在使用内置默认 JWT 密钥时打印醒目告警；
 * 2) 检测到管理员/教师账号仍使用默认弱口令（如 admin/123456）时自动标记
 *    {@code must_change_pwd=1}，由 {@code AuthInterceptor} 强制其首次登录先改密码，
 *    未改密前除改密/退出/登录信息外的业务接口一律拒绝。
 */
@Component
public class FirstStartSecurityGuard implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstStartSecurityGuard.class);

    /** 与 application.yml / start.bat 中开箱即用默认密钥一致 */
    public static final String DEFAULT_JWT_SECRET =
            "e140ynEuCBaV82iqk4tZcMlkqY2rirMqG1quHOhTFI6KrhYtCRuo6fmgTNIfGIif";

    public static final String DEFAULT_WEAK_PASSWORD = "123456";

    @Value("${jwt.secret:}")
    private String jwtSecret;

    @Value("${security.first-start-force-pwd:true}")
    private boolean forcePwd;

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;

    public FirstStartSecurityGuard(UserService userService, PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (DEFAULT_JWT_SECRET.equals(jwtSecret)) {
            log.warn("[SECURITY] 当前使用内置默认 JWT_SECRET，生产环境必须通过环境变量 JWT_SECRET 设置随机密钥！");
        }
        if (!forcePwd) {
            return;
        }
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().and(w -> w.eq(User::getIsAdmin, 1).or().ne(User::getUserKind, 0));
        int weakCount = 0;
        for (User user : userService.list(query)) {
            if (matchesDefaultWeakPassword(user.getPassword())) {
                if (user.getMustChangePwd() == null || user.getMustChangePwd() != 1) {
                    user.setMustChangePwd(1);
                    userService.updateById(user);
                }
                weakCount++;
            }
        }
        if (weakCount > 0) {
            log.warn("[SECURITY] 发现 {} 个管理员/教师账号仍使用默认弱口令，已强制标记首次登录必须修改密码", weakCount);
        }
    }

    /** 是否为默认弱口令（兼容历史明文与 BCrypt 哈希） */
    public boolean matchesDefaultWeakPassword(String stored) {
        if (stored == null || stored.isBlank()) {
            return false;
        }
        if (DEFAULT_WEAK_PASSWORD.equals(stored)) {
            return true;
        }
        try {
            return stored.startsWith("$2") && passwordEncoder.matches(DEFAULT_WEAK_PASSWORD, stored);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
