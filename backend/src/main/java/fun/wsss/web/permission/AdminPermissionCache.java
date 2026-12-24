package fun.wsss.web.permission;

import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理员权限缓存（v1.2）
 *
 * <p>契约要求权限从数据库实时读取，保证超管改权限后立即生效；但每个请求都查库会放大写操作代价，
 * 这里做一个 5 秒的短缓存：超管改动权限时由 {@code AdminAccountController} 主动 {@link #evict(Long)}，
 * 所以"改完立刻生效"这条要求在功能上仍然成立，缓存只兜住并发请求。
 *
 * @author backend-dev（jxty-club-app 阶段3）
 */
@Component
public class AdminPermissionCache {

    /** 缓存有效期：5 秒（契约 §3 允许的简单方案） */
    private static final long TTL_MILLIS = 5_000L;

    /**
     * 权限快照
     *
     * @param superAdmin           是否超级管理员（is_super = 1）
     * @param normalAdmin          是否普通管理员（is_admin = 1 且不是超管）
     * @param permissionsConfigured 数据库中 permissions 是否为非 NULL（NULL 表示 v1 老数据，按全量权限兼容）
     * @param permissions          权限 key 列表
     */
    public record Snapshot(boolean superAdmin,
                           boolean normalAdmin,
                           boolean permissionsConfigured,
                           List<String> permissions) {
    }

    private record Entry(Snapshot snapshot, long expireAt) {
    }

    private final Map<Long, Entry> cache = new ConcurrentHashMap<>();

    private final UserService userService;

    public AdminPermissionCache(UserService userService) {
        this.userService = userService;
    }

    /**
     * 取当前用户的权限快照。用户不存在时返回 {@code null}。
     *
     * @param userId 用户ID
     * @return 权限快照或 null
     */
    public Snapshot snapshot(Long userId) {
        if (userId == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        Entry cached = cache.get(userId);
        if (cached != null && cached.expireAt() > now) {
            return cached.snapshot();
        }
        User user = userService.getById(userId);
        // v2.1.2 S-09：禁用账号立即失效，旧 token 不再被权限缓存放行
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            cache.remove(userId);
            return null;
        }
        Snapshot snapshot = new Snapshot(
                PermissionCatalog.isSuper(user),
                PermissionCatalog.isNormalAdmin(user),
                user.getPermissions() != null,
                PermissionCatalog.parse(user.getPermissions()));
        cache.put(userId, new Entry(snapshot, now + TTL_MILLIS));
        return snapshot;
    }

    /**
     * 失效单个用户的缓存（改权限 / 改状态 / 删号后调用，保证立即生效）
     *
     * @param userId 用户ID
     */
    public void evict(Long userId) {
        if (userId != null) {
            cache.remove(userId);
        }
    }
}
