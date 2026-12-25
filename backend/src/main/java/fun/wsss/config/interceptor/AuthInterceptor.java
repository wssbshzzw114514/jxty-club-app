package fun.wsss.config.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import fun.wsss.config.jwt.JwtUtils;
import fun.wsss.config.jwt.TokenBlacklist;
import fun.wsss.status.StatusCode;
import fun.wsss.web.user.entity.User;
import fun.wsss.web.user.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import fun.wsss.utils.ResultUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;
import java.util.Set;

/**
 * 登录认证拦截器
 *
 * <p>公开接口（首页、列表、详情等）允许游客访问，但**如果带了有效 token 仍会解析身份**，
 * 这样同一个接口对不同身份可以给出不同结果（例如管理员能看到草稿）。
 *
 * <p>公开规则按「方法 + 路径」匹配：同样是 /api/team/*，GET 是公开的详情，
 * DELETE 仍然需要登录，不会被误放行。
 *
 * @author Wsssfun
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    /** 公开接口：方法 + Ant 路径 */
    private record Rule(String method, String pattern) {
    }

    private static final List<Rule> PUBLIC_RULES = List.of(
            new Rule("POST", "/api/user/login"),
            new Rule("POST", "/api/user/register"),
            new Rule("POST", "/api/user/forgot/query"),
            new Rule("POST", "/api/user/forgot/reset"),
            new Rule("GET", "/api/news/list"),
            new Rule("GET", "/api/news/detail/**"),
            new Rule("GET", "/api/news/getTopActivity"),
            new Rule("GET", "/api/news/getTopNotice"),
            new Rule("GET", "/api/news/getNewActivity"),
            new Rule("GET", "/api/news/getNewNotice"),
            new Rule("GET", "/api/team/list"),
            new Rule("GET", "/api/team/getTopTeam"),
            new Rule("GET", "/api/team/*"),
            new Rule("GET", "/api/team/*/members"),
            new Rule("GET", "/api/category/list"),
            new Rule("GET", "/api/category/getSelectList"),
            new Rule("GET", "/api/signup/count"),
            // 学生身份绑定与登录（v1.8）：绑定用身份证核验、登录用手机号密码，都是未登录接口
            new Rule("POST", "/api/auth/student-login"),
            new Rule("POST", "/api/auth/student-bind"),
            new Rule("POST", "/api/auth/student-verify"),
            new Rule("POST", "/api/auth/wechat-login"),
            new Rule("GET", "/api/auth/providers"),
            // WebUI 未登录时也要显示客户端连接地址
            new Rule("GET", "/api/webui/access-info"),
            // 学生登录前需要选班级、姓名（本项目新增，仅返回姓名不含身份证）
            new Rule("GET", "/api/roster/classes"),
            new Rule("GET", "/api/roster/names")
    );

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    /** v2.1.3 P0-01：首次登录强制改密白名单（改密 / 退出 / 查看自身信息 / 静态页面） */
    private static final Set<String> MUST_CHANGE_PWD_ALLOWED = Set.of(
            "/api/user/password", "/api/user/logout", "/api/user/info",
            "/api/auth/providers", "/api/webui/access-info",
            "/", "/index.html", "/app.js", "/app.css");

    private final JwtUtils jwtUtils;
    private final TokenBlacklist tokenBlacklist;
    private final ObjectMapper objectMapper;
    private final UserService userService;

    @Value("${security.first-start-force-pwd:true}")
    private boolean forcePwd;

    public AuthInterceptor(JwtUtils jwtUtils, TokenBlacklist tokenBlacklist, ObjectMapper objectMapper,
                           UserService userService) {
        this.jwtUtils = jwtUtils;
        this.tokenBlacklist = tokenBlacklist;
        this.objectMapper = objectMapper;
        this.userService = userService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 放行 OPTIONS 预检请求
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        boolean publicPath = isPublic(request);
        String token = request.getHeader("token");

        if (token != null && !token.isEmpty()) {
            if (jwtUtils.validateToken(token)) {
                String jti = jwtUtils.getJti(token);
                if (tokenBlacklist.isRevoked(jti)) {
                    // 已登出的 token：公开接口按游客处理，其余接口直接拒绝
                    if (!publicPath) {
                        writeError(request, response, "登录已失效，请重新登录", StatusCode.UNAUTHORIZED);
                        return false;
                    }
                    return true;
                }
                // 将用户信息存入 request 属性，供 Controller / AdminInterceptor 使用
                request.setAttribute("userId", jwtUtils.getUserId(token));
                request.setAttribute("username", jwtUtils.getUsername(token));
                request.setAttribute("isAdmin", jwtUtils.getIsAdmin(token));
                request.setAttribute("jti", jti);
                request.setAttribute("tokenExpiration", jwtUtils.getExpiration(token).getTime());
                // v2.1.3 P0-01：默认弱口令账号在改密前禁止访问业务接口
                if (forcePwd && !MUST_CHANGE_PWD_ALLOWED.contains(request.getRequestURI())) {
                    User current = userService.getById((Long) request.getAttribute("userId"));
                    if (current != null && current.getMustChangePwd() != null && current.getMustChangePwd() == 1) {
                        writeError(request, response, "首次登录必须修改默认密码", StatusCode.FORBIDDEN);
                        return false;
                    }
                }
                return true;
            }
            if (!publicPath) {
                writeError(request, response, "登录已过期，请重新登录", StatusCode.UNAUTHORIZED);
                return false;
            }
            // 公开接口上带了失效 token：按游客处理
            return true;
        }

        if (publicPath) {
            return true;
        }

        writeError(request, response, "未登录，请先登录", StatusCode.UNAUTHORIZED);
        return false;
    }

    private boolean isPublic(HttpServletRequest request) {
        String method = request.getMethod().toUpperCase();
        String uri = request.getRequestURI();
        for (Rule rule : PUBLIC_RULES) {
            if (rule.method().equals(method) && pathMatcher.match(rule.pattern(), uri)) {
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
