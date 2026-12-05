package fun.wsss.web.roster.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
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
 *
 * <p><b>v1.8 安全约束</b>：花名册里的学生账号<b>永远是学生身份</b>。
 * 即使库里存的历史数据被改坏、或者有别的接口把 {@code is_admin} 传成了 1，
 * 这里的 {@link #ensureAccount} 也会把它纠正回普通学生 ——
 * 管理员账号必须由超管在「管理员账号」页面手动创建，不能从学生列表里直接提权。
 *
 * @author backend-dev（jxty-club-app 阶段2 / v1.8 加固）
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
     * 取学生账号，不存在则创建
     *
     * <p>已存在的账号会被纠正为学生身份：{@code is_admin=0}、{@code is_super=0}、
     * {@code user_kind=0}、权限清空。管理员身份只能从「管理员账号」页面授予。
     *
     * @param roster 花名册行
     * @return 对应账号
     */
    public User ensureAccount(StudentRoster roster) {
        String username = "stu_" + roster.getId();
        QueryWrapper<User> query = new QueryWrapper<>();
        // 这里不能再按 user_kind 过滤：历史脏数据可能把学生账号的 kind 改成了管理员，
        // 需要按 LIMIT 1 找到它并纠正回学生身份（见 normalizeToStudent）
        query.lambda().eq(User::getUsername, username).last("LIMIT 1");
        User user = userService.getOne(query);
        if (user != null) {
            normalizeToStudent(user);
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
        user.setIsSuper(0);
        user.setPermissions(null);
        user.setUserKind(UserKindUtils.KIND_STUDENT);
        user.setBindStatus(0);
        user.setMustChangePwd(0);
        user.setRosterId(roster.getId());
        userService.save(user);
        return user;
    }

    /**
     * 纠正被提权的学生账号：清掉管理员标识与权限
     *
     * <p>只在确实需要纠正时才写库，避免每次查账号都多一次 UPDATE。
     */
    private void normalizeToStudent(User user) {
        boolean dirty = false;
        if (user.getIsAdmin() != null && user.getIsAdmin() == 1) {
            user.setIsAdmin(0);
            dirty = true;
        }
        if (user.getIsSuper() != null && user.getIsSuper() == 1) {
            user.setIsSuper(0);
            dirty = true;
        }
        if (user.getUserKind() == null || user.getUserKind() != UserKindUtils.KIND_STUDENT) {
            user.setUserKind(UserKindUtils.KIND_STUDENT);
            dirty = true;
        }
        if (user.getPermissions() != null && !user.getPermissions().isBlank()) {
            user.setPermissions(null);
            dirty = true;
        }
        if (user.getRosterId() == null && user.getUsername() != null
                && user.getUsername().startsWith("stu_")) {
            try {
                user.setRosterId(Long.parseLong(user.getUsername().substring("stu_".length())));
                dirty = true;
            } catch (NumberFormatException ignore) {
                // 非标准 stu_ 前缀，忽略
            }
        }
        if (dirty) {
            UpdateWrapper<User> update = new UpdateWrapper<>();
            update.lambda()
                    .eq(User::getUserId, user.getUserId())
                    .set(User::getIsAdmin, 0)
                    .set(User::getIsSuper, 0)
                    .set(User::getPermissions, null)
                    .set(User::getUserKind, UserKindUtils.KIND_STUDENT)
                    .set(User::getRosterId, user.getRosterId());
            userService.update(update);
        }
    }
}
