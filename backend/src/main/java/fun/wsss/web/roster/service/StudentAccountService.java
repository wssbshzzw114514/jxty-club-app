package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.web.roster.entity.StudentRoster;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.entity.UserKindUtils;
import fun.wsss.web.user.service.UserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * 花名册学生 → 登录账号 的映射服务。
 *
 * <p>账号命名约定 {@code stu_{rosterId}}，与学生核验登录（AuthController）保持一致：
 * 无论学生是先登录、还是被管理员直接从花名册拉进社团，用的都是同一个账号。
 */
@Service
public class StudentAccountService {

    private final UserService userService;
    private final PasswordEncoder passwordEncoder;

    public StudentAccountService(UserService userService, PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 取学生账号，不存在则创建（随机密码，学生用核验登录，不需要知道密码）
     *
     * @param roster 花名册行
     * @return 对应账号
     */
    public User ensureAccount(StudentRoster roster) {
        String username = "stu_" + roster.getId();
        QueryWrapper<User> query = new QueryWrapper<>();
        query.lambda().eq(User::getUsername, username).last("LIMIT 1");
        User user = userService.getOne(query);
        if (user != null) {
            return user;
        }
        user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setNickname(roster.getRealName());
        user.setPhone(roster.getPhone());
        user.setSex("0");
        user.setStatus(1);
        user.setIsAdmin(0);
        user.setUserKind(UserKindUtils.KIND_STUDENT);
        userService.save(user);
        return user;
    }
}
