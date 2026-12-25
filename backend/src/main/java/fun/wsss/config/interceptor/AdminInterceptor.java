package fun.wsss.config.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.web.permission.AdminPermissionCache;
import fun.wsss.web.permission.PermissionCatalog;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 管理接口鉴权拦截器
 *
 * <p>v1 规则（保留）：
 * <ol>
 *   <li>写操作（非 GET / HEAD / OPTIONS）必须是管理员；</li>
 *   <li>读操作默认放行，但 {@code ADMIN_ONLY_READ_PATHS} 里的接口例外。</li>
 * </ol>
 *
 * <p>v1.2 新增（契约《v1.2-管理员权限契约》§3）：
 * <ol>
 *   <li><b>超级管理员</b>（is_super = 1）全部放行；</li>
 *   <li><b>普通管理员</b>按 URI 映射到模块 key 校验 permissions；</li>
 *   <li>敏感操作额外要求 {@code roster.import} / {@code report.export}；</li>
 *   <li>{@code /api/admin-account/**} 仅超管；</li>
 *   <li>未匹配模块的写接口沿用"是管理员即可"，避免误伤基座接口。</li>
 * </ol>
 * 权限从数据库实时读取（{@link AdminPermissionCache} 做 5 秒短缓存，超管改权限时主动失效），
 * 因此超管改完权限后<b>同一个 token 的下一个请求就生效</b>，不需要重新登录。
 *
 * <p>成员模块不在拦截范围内：加入 / 退出社团是普通用户的正常操作，
 * 其权限已由 {@code MemberController} 按记录归属判定。
 *
 * @author Wsssfun
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    /**
     * 只读但同样只给管理员看的接口（会暴露全员手机号等隐私信息）
     */
    private static final Set<String> ADMIN_ONLY_READ_PATHS = Set.of(
            "/api/user/list",
            "/api/stats/overview",
            "/api/audit/list",
            // v2.1：日志文件与诊断包含运行日志，同样只给管理员看
            "/api/audit/logs",
            "/api/audit/diagnostic"
    );

    /**
     * 只读接口对应的模块 key：普通管理员没有该模块权限时也不能看
     */
    private static final String USER_LIST_MODULE = PermissionCatalog.TEACHER;
    private static final String STATS_MODULE = PermissionCatalog.TEACHER;
    private static final String AUDIT_MODULE = PermissionCatalog.CONFIG;

    /**
     * 自助接口：登录用户操作自己的数据，不属于管理操作
     */
    private static final Set<String> SELF_SERVICE_PATHS = Set.of(
            "/api/user/profile",
            "/api/user/password",
            "/api/user/verify-password",
            "/api/user/refresh",
            "/api/user/logout",
            "/api/user/avatar",
            "/api/user/security-question",
            "/api/user/forgot/query",
            "/api/user/forgot/reset",
            "/api/upload/avatar",
            "/api/upload/club"
    );

    /**
     * 走 v1 严格规则（写操作必须是管理员）的基座路径。
     * 其余受管路径（花名册 / 教师 / 考勤 / 报表 / 配置 / 社团申请）的写权限由各自 Controller
     * 按"社团管理者"等业务规则判定，这里只对**普通管理员**做模块权限校验，不拦住教师/社长。
     */
    private static final List<String> LEGACY_ADMIN_ONLY_PREFIXES = List.of(
            "/api/user",
            "/api/team",
            "/api/category",
            "/api/upload",
            "/api/stats"
    );

    /** 管理员账号模块：仅超管 */
    private static final String ADMIN_ACCOUNT_PREFIX = "/api/admin-account";

    /**
     * 数据管理的高危写接口：仅超管
     *
     * <p>重置与导入会覆盖全部业务数据，不可逆，因此权限收到最严一档。
     * 只读的导出与概览不受此限制，走「软件配置」权限即可。
     */
    private static final List<String> DANGER_DATA_PATHS = List.of(
            "/api/webui/data-reset",
            "/api/webui/data-import",
            // v1.14：签发高危令牌本身也是「仅超管」动作，普通管理员持 CONFIG 权限也不能签
            "/api/webui/danger-token"
    );

    private final ObjectMapper objectMapper;
    private final AdminPermissionCache permissionCache;

    public AdminInterceptor(ObjectMapper objectMapper, AdminPermissionCache permissionCache) {
        this.objectMapper = objectMapper;
        this.permissionCache = permissionCache;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String method = request.getMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }

        String uri = request.getRequestURI();
        Object userIdAttr = request.getAttribute("userId");
        Long userId = userIdAttr instanceof Long ? (Long) userIdAttr : null;
        Object isAdminAttr = request.getAttribute("isAdmin");
        Integer tokenIsAdmin = isAdminAttr instanceof Integer ? (Integer) isAdminAttr : null;

        AdminPermissionCache.Snapshot snapshot = permissionCache.snapshot(userId);

        // 1) 管理员账号管理：任何方法都只有超管能进
        if (isAdminAccountPath(uri)) {
            if (snapshot != null && snapshot.superAdmin()) {
                return true;
            }
            writeError(request, response, "仅超级管理员可管理管理员账号", StatusCode.FORBIDDEN);
            return false;
        }

        // 2) 数据重置 / 导入：不可逆操作，只有超管能执行
        //    （导出与概览是只读，归「软件配置」权限）
        if (isDangerDataPath(uri)) {
            if (snapshot != null && snapshot.superAdmin()) {
                return true;
            }
            writeError(request, response, "数据重置与导入仅超级管理员可执行", StatusCode.FORBIDDEN);
            return false;
        }

        boolean isRead = "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method);
        boolean adminOnlyRead = ADMIN_ONLY_READ_PATHS.contains(uri);

        // 2) 普通读接口默认放行（列表、详情等游客也可能要用）；
        //    v2.1.3 P0-03：普通管理员的只读请求同样按模块 permissions 精细收口
        if (isRead && !adminOnlyRead) {
            if (snapshot != null && snapshot.normalAdmin() && snapshot.permissionsConfigured()) {
                List<String> required = requiredPermissions(uri, false);
                for (String key : required) {
                    if (!PermissionCatalog.contains(snapshot.permissions(), key)) {
                        writeError(request, response, "没有该模块的操作权限", StatusCode.FORBIDDEN);
                        return false;
                    }
                }
            }
            return true;
        }

        // 3) 超管全放行
        if (snapshot != null && snapshot.superAdmin()) {
            return true;
        }

        // 4) 普通管理员：按模块校验（permissions 为 NULL 的 v1 老数据按全量兼容）
        if (snapshot != null && snapshot.normalAdmin()) {
            if (!snapshot.permissionsConfigured()) {
                return true;
            }
            List<String> required = requiredPermissions(uri, adminOnlyRead);
            for (String key : required) {
                if (!PermissionCatalog.contains(snapshot.permissions(), key)) {
                    writeError(request, response, "没有该模块的操作权限", StatusCode.FORBIDDEN);
                    return false;
                }
            }
            return true;
        }

        // 5) 非管理员（或库里查不到该用户）：沿用 v1 判定，只看 token 里的 isAdmin。
        //    但如果库里明确已不是管理员（被删除/降权），旧 token 不能继续当管理员用。
        if (tokenIsAdmin != null && tokenIsAdmin == 1) {
            if (snapshot != null && !snapshot.normalAdmin() && !snapshot.superAdmin()) {
                writeError(request, response, "没有权限执行该操作", StatusCode.FORBIDDEN);
                return false;
            }
            return true;
        }

        // 改自己的资料/密码不需要管理员，token 已在 AuthInterceptor 校验过
        if (SELF_SERVICE_PATHS.contains(uri)) {
            return true;
        }

        // 非基座模块的写接口：交给 Controller 按业务规则判定（教师、社长同样能操作考勤/报表）
        if (!adminOnlyRead && !matchesAny(uri, LEGACY_ADMIN_ONLY_PREFIXES)) {
            return true;
        }

        writeError(request, response, "没有权限执行该操作", StatusCode.FORBIDDEN);
        return false;
    }

    /**
     * URI -> 需要的权限 key 列表（顺序无关，全部满足才放行）
     *
     * @param uri          请求路径
     * @param adminOnlyRead 是否属于"只读但仅管理员可见"的接口
     * @return 权限 key 列表；未匹配到模块时返回空列表（= 是管理员即可）
     */
    private List<String> requiredPermissions(String uri, boolean adminOnlyRead) {
        List<String> keys = new ArrayList<>();
        if (adminOnlyRead) {
            if (AdminInterceptor.ADMIN_ONLY_READ_PATHS.contains(uri)) {
                if ("/api/user/list".equals(uri)) {
                    keys.add(USER_LIST_MODULE);
                } else if ("/api/stats/overview".equals(uri)) {
                    keys.add(STATS_MODULE);
                } else {
                    keys.add(AUDIT_MODULE);
                }
            }
            return keys;
        }

        if (uri.startsWith("/api/roster/import")) {
            keys.add(PermissionCatalog.ROSTER);
            keys.add(PermissionCatalog.ROSTER_IMPORT);
            return keys;
        }
        if (uri.startsWith("/api/roster")) {
            keys.add(PermissionCatalog.ROSTER);
            return keys;
        }
        if (uri.startsWith("/api/teacher")) {
            keys.add(PermissionCatalog.TEACHER);
            return keys;
        }
        if (uri.startsWith("/api/team-apply")
                || uri.startsWith("/api/category")
                || uri.startsWith("/api/team")) {
            keys.add(PermissionCatalog.TEAM);
            return keys;
        }
        if (uri.startsWith("/api/attendance")) {
            keys.add(PermissionCatalog.ATTENDANCE);
            return keys;
        }
        if (uri.startsWith("/api/config")) {
            keys.add(PermissionCatalog.CONFIG);
            return keys;
        }
        // 数据管理（导出 / 概览 / 签发一次性令牌）归「软件配置」权限；
        // 重置与导入由超管规则单独拦截
        if (uri.startsWith("/api/webui/data-") || uri.equals("/api/webui/danger-token")) {
            keys.add(PermissionCatalog.CONFIG);
            return keys;
        }
        if (uri.startsWith("/api/news")) {
            keys.add(PermissionCatalog.NEWS);
            return keys;
        }
        if (uri.startsWith("/api/report")) {
            keys.add(PermissionCatalog.REPORT);
            if (uri.contains("export")) {
                keys.add(PermissionCatalog.REPORT_EXPORT);
            }
            return keys;
        }
        return keys;
    }

    private boolean isAdminAccountPath(String uri) {
        return uri.equals(ADMIN_ACCOUNT_PREFIX) || uri.startsWith(ADMIN_ACCOUNT_PREFIX + "/");
    }

    /** 是否是不可逆的数据操作接口 */
    private boolean isDangerDataPath(String uri) {
        return DANGER_DATA_PATHS.contains(uri);
    }

    private boolean matchesAny(String uri, List<String> prefixes) {
        for (String prefix : prefixes) {
            // 用「相等或前缀 + /」判定，避免 /api/team 把 /api/team-apply 一起吞掉
            if (uri.equals(prefix) || uri.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response, String msg, int code) throws Exception {
        AuditContext.markResult(request, code, msg);
        response.setContentType("application/json;charset=UTF-8");
        response.setStatus(200);
        response.getWriter().write(objectMapper.writeValueAsString(ResultUtils.error(msg, code)));
    }
}
