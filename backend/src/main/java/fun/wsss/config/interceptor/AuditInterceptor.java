package fun.wsss.config.interceptor;

import fun.wsss.web.audit.entity.AuditLog;
import fun.wsss.web.audit.service.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Date;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 操作审计拦截器
 *
 * <p>记录规则（v2.1 增强）：
 * <ul>
 *   <li>写请求（POST / PUT / DELETE / PATCH）全部记录；</li>
 *   <li>读请求只在失败时记录（业务码≠200 或 HTTP 状态码≥400 或抛异常），成功读请求不记，避免刷爆表；</li>
 *   <li>同时写入操作日志表与滚动日志文件（logger=fun.wsss.audit），即使写库失败也能在文件里查到；</li>
 *   <li>记录业务返回码、结果提示、异常摘要、具体操作（控制器.方法）、客户端版本、脱敏后的查询串；</li>
 *   <li>出于安全考虑不记录请求体——登录、改密码这些接口的参数里有明文密码。</li>
 * </ul>
 *
 * @author Wsssfun
 */
@Component
public class AuditInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuditInterceptor.class);

    /** 独立审计日志通道：logback 文件与控制台都会输出，便于按 AUDIT 关键字 grep */
    private static final Logger AUDIT = LoggerFactory.getLogger("fun.wsss.audit");

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE", "PATCH");

    /** 查询串中敏感键脱敏 */
    private static final Pattern SENSITIVE_QUERY = Pattern.compile(
            "(?i)(password|passwd|pwd|token|idcard|id_card|secret|code)=([^&]*)");
    /** JWT 形态字符串脱敏 */
    private static final Pattern JWT_LIKE = Pattern.compile("eyJ[A-Za-z0-9._-]{20,}");

    private final AuditLogService auditLogService;

    public AuditInterceptor(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute(AuditContext.ATTR_START, System.currentTimeMillis());
        if (handler instanceof HandlerMethod handlerMethod) {
            String action = handlerMethod.getBeanType().getSimpleName() + "." + handlerMethod.getMethod().getName();
            request.setAttribute(AuditContext.ATTR_ACTION, AuditContext.truncate(action, 100));
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        String path = request.getRequestURI();
        try {
            String method = request.getMethod().toUpperCase();
            int httpStatus = response.getStatus();
            Integer bizCode = attrInt(request, AuditContext.ATTR_BIZ_CODE);
            if (bizCode == null) {
                bizCode = ex != null || httpStatus >= 400 ? httpStatus : 200;
            }
            boolean failed = (bizCode != null && bizCode != 200) || httpStatus >= 400 || ex != null;

            boolean write = WRITE_METHODS.contains(method);
            // 写请求必记；读请求仅在失败时记
            if (!write && !failed) {
                return;
            }

            AuditLog record = new AuditLog();
            Object userId = request.getAttribute("userId");
            if (userId instanceof Long) {
                record.setUserId((Long) userId);
            }
            Object username = request.getAttribute("username");
            if (username instanceof String) {
                record.setUsername((String) username);
            }
            record.setMethod(method);
            record.setPath(path.length() > 200 ? path.substring(0, 200) : path);
            record.setIp(clientIp(request));
            record.setStatus(httpStatus);
            long durationMs = 0L;
            Object start = request.getAttribute(AuditContext.ATTR_START);
            if (start instanceof Long startMs) {
                durationMs = Math.max(0L, System.currentTimeMillis() - startMs);
                record.setDurationMs((int) Math.min(Integer.MAX_VALUE, durationMs));
            }
            record.setBizCode(bizCode);
            record.setAction(attrString(request, AuditContext.ATTR_ACTION));

            String resultMsg = attrString(request, AuditContext.ATTR_RESULT_MSG);
            if (resultMsg == null && ex != null) {
                resultMsg = ex.getClass().getSimpleName();
            }
            if (resultMsg == null && failed) {
                resultMsg = "HTTP " + httpStatus;
            }
            record.setResultMsg(resultMsg);

            String errorDetail = attrString(request, AuditContext.ATTR_ERROR_DETAIL);
            if (errorDetail == null && ex != null) {
                errorDetail = AuditContext.describeError(ex);
            }
            record.setErrorDetail(errorDetail);

            record.setClientInfo(AuditContext.truncate(request.getHeader("X-Client-Info"), 100));
            record.setQueryString(sanitizeQuery(request.getQueryString()));
            record.setCreateTime(new Date());

            writeAuditFile(record, failed, durationMs);

            try {
                auditLogService.save(record);
            } catch (Exception e) {
                // 审计写库失败不影响业务；文件日志已留下记录
                log.warn("写入审计日志失败 path={}", path, e);
            }
        } catch (Exception e) {
            log.warn("组装审计日志失败 path={}", path, e);
        }
    }

    /**
     * 写文件日志（控制台 + logs/club-server.log），字段一行可 grep
     */
    private void writeAuditFile(AuditLog r, boolean failed, long durationMs) {
        String user = r.getUsername() != null
                ? r.getUsername() + (r.getUserId() != null ? "(" + r.getUserId() + ")" : "")
                : (r.getUserId() != null ? String.valueOf(r.getUserId()) : "-");
        StringBuilder sb = new StringBuilder("AUDIT ");
        sb.append(failed ? "FAIL" : "OK")
                .append(" user=").append(user)
                .append(" action=").append(r.getAction() == null ? "-" : r.getAction())
                .append(' ').append(r.getMethod()).append(' ').append(r.getPath())
                .append(" bizCode=").append(r.getBizCode())
                .append(" http=").append(r.getStatus())
                .append(" dur=").append(durationMs).append("ms")
                .append(" ip=").append(r.getIp() == null ? "-" : r.getIp())
                .append(" client=").append(r.getClientInfo() == null ? "-" : r.getClientInfo());
        if (r.getQueryString() != null) {
            sb.append(" query=").append(r.getQueryString());
        }
        if (r.getResultMsg() != null) {
            sb.append(" msg=\"").append(r.getResultMsg()).append('"');
        }
        if (r.getErrorDetail() != null) {
            sb.append(" error=\"").append(r.getErrorDetail()).append('"');
        }
        if (failed) {
            AUDIT.warn(sb.toString());
        } else {
            AUDIT.info(sb.toString());
        }
    }

    private static Integer attrInt(HttpServletRequest request, String name) {
        Object value = request.getAttribute(name);
        return value instanceof Integer i ? i : null;
    }

    private static String attrString(HttpServletRequest request, String name) {
        Object value = request.getAttribute(name);
        return value instanceof String s && !s.isBlank() ? s : null;
    }

    /**
     * 查询串脱敏 + 截断（避免敏感值落库）
     */
    static String sanitizeQuery(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String masked = SENSITIVE_QUERY.matcher(query).replaceAll("$1=***");
        masked = JWT_LIKE.matcher(masked).replaceAll("***");
        return masked.length() > 300 ? masked.substring(0, 300) : masked;
    }

    /**
     * 取真实客户端 IP（兼容反向代理）
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }
}
