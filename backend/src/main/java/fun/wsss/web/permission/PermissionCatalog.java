package fun.wsss.web.permission;

import fun.wsss.web.user.entity.User;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 管理员权限清单（v1.2）
 *
 * <p>权限 key 与契约《v1.2-管理员权限契约》§1.1 一一对应：
 * 6 个模块级（{@code roster / teacher / team / attendance / report / config}）
 * + 2 个敏感操作（{@code roster.import / report.export}，需同时拥有父模块）。
 * {@code account}（管理员账号管理）不作为可分配权限，只有超管能进。
 *
 * @author backend-dev（jxty-club-app 阶段3）
 */
public final class PermissionCatalog {

    /** 超管的全量通配符 */
    public static final String WILDCARD = "*";

    public static final String ROSTER = "roster";
    public static final String ROSTER_IMPORT = "roster.import";
    public static final String TEACHER = "teacher";
    public static final String TEAM = "team";
    public static final String ATTENDANCE = "attendance";
    public static final String REPORT = "report";
    public static final String REPORT_EXPORT = "report.export";
    public static final String CONFIG = "config";
    public static final String NEWS = "news";

    /**
     * 权限项
     *
     * @param key       权限 key
     * @param name      中文名（前端展示）
     * @param group     分组（前端按组渲染多选）
     * @param sensitive 是否敏感操作（勾选时需自动勾上父模块）
     */
    public record Item(String key, String name, String group, boolean sensitive) {
    }

    /** 全部可分配权限（顺序即前端展示顺序） */
    private static final List<Item> ALL = List.of(
            new Item(ROSTER, "花名册", "学生管理", false),
            new Item(ROSTER_IMPORT, "花名册导入", "学生管理", true),
            new Item(TEACHER, "教师管理", "教师管理", false),
            new Item(TEAM, "社团管理", "社团管理", false),
            new Item(ATTENDANCE, "考勤", "考勤管理", false),
            new Item(REPORT, "报表", "数据报表", false),
            new Item(REPORT_EXPORT, "报表导出", "数据报表", true),
            new Item(CONFIG, "软件配置", "系统设置", false),
            new Item(NEWS, "公告发布", "系统设置", false)
    );

    private static final Set<String> KEYS = ALL.stream()
            .map(Item::key)
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

    private PermissionCatalog() {
    }

    /**
     * 全部可分配权限清单
     *
     * @return 权限项列表（不可变）
     */
    public static List<Item> items() {
        return ALL;
    }

    /**
     * 权限 key 白名单
     *
     * @return key 集合（不可变）
     */
    public static Set<String> keys() {
        return KEYS;
    }

    /**
     * 是否为合法权限 key
     *
     * @param key 待校验 key
     * @return 是否合法
     */
    public static boolean isValid(String key) {
        return key != null && KEYS.contains(key);
    }

    /**
     * 敏感权限项对应的父模块（如 roster.import -> roster）
     *
     * @param key 权限 key
     * @return 父模块 key；非敏感项或未知项返回 null
     */
    public static String parentOf(String key) {
        if (ROSTER_IMPORT.equals(key)) {
            return ROSTER;
        }
        if (REPORT_EXPORT.equals(key)) {
            return REPORT;
        }
        return null;
    }

    /**
     * 解析数据库里的逗号分隔权限串
     *
     * @param permissions 形如 {@code roster,roster.import}
     * @return 权限列表（去空、去重、保持顺序；null 或空串返回空列表）
     */
    public static List<String> parse(String permissions) {
        if (permissions == null || permissions.isBlank()) {
            return new ArrayList<>();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String raw : permissions.split(",")) {
            String key = raw.trim();
            if (!key.isEmpty()) {
                result.add(key);
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * 序列化为数据库存储格式（逗号分隔）
     *
     * @param permissions 权限集合（可为 null）
     * @return 逗号分隔串；空集合返回空串
     */
    public static String join(Collection<String> permissions) {
        if (permissions == null || permissions.isEmpty()) {
            return "";
        }
        return String.join(",", permissions);
    }

    /**
     * 登录返回的权限集合：超管返回 ["*"]，其他人解析库里的逗号串
     *
     * @param user 用户（可为 null）
     * @return 权限列表
     */
    public static List<String> loginPermissions(User user) {
        if (user == null) {
            return new ArrayList<>();
        }
        if (isSuper(user)) {
            List<String> wildcard = new ArrayList<>();
            wildcard.add(WILDCARD);
            return wildcard;
        }
        return parse(user.getPermissions());
    }

    /**
     * 是否超级管理员
     *
     * @param user 用户（可为 null）
     * @return is_super = 1 时为 true
     */
    public static boolean isSuper(User user) {
        return user != null && user.getIsSuper() != null && user.getIsSuper() == 1;
    }

    /**
     * 是否普通管理员（is_admin = 1 且不是超管）
     *
     * @param user 用户（可为 null）
     * @return 是否普通管理员
     */
    public static boolean isNormalAdmin(User user) {
        return user != null && user.getIsAdmin() != null && user.getIsAdmin() == 1 && !isSuper(user);
    }

    /**
     * 普通管理员的权限集合是否包含指定 key（{@code *} 视为全部包含）
     *
     * @param permissions 权限列表
     * @param key         需要的权限 key
     * @return 是否包含
     */
    public static boolean contains(Collection<String> permissions, String key) {
        if (permissions == null || key == null) {
            return false;
        }
        return permissions.contains(WILDCARD) || permissions.contains(key);
    }
}
