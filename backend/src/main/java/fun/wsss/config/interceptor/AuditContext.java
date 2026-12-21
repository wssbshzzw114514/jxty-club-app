package fun.wsss.config.interceptor;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 审计上下文：在请求属性里暂存「业务结果 / 异常摘要 / 具体操作」，
 * 供 {@link AuditInterceptor} 在 afterCompletion 统一落库与写日志。
 *
 * <p>v2.1：原来审计只记 HTTP 状态码，而本项目除鉴权拒绝外一律 HTTP 200（失败体现在 ResultVo.code），
 * 导致操作日志里看不出失败。这里由 ResponseBodyAdvice 与各拦截器 / 全局异常处理器写入真实结果，
 * 请求结束后由审计拦截器读取。
 *
 * @author Wsssfun
 */
public final class AuditContext {

    /** 请求开始时间戳（毫秒） */
    static final String ATTR_START = "auditStart";
    /** 具体操作：控制器.方法 */
    static final String ATTR_ACTION = "auditAction";
    /** 业务返回码（ResultVo.code） */
    static final String ATTR_BIZ_CODE = "auditBizCode";
    /** 返回给用户的提示 */
    static final String ATTR_RESULT_MSG = "auditResultMsg";
    /** 异常类型与消息摘要 */
    static final String ATTR_ERROR_DETAIL = "auditErrorDetail";

    private AuditContext() {
    }

    /**
     * 记录业务返回结果（成功或失败的 code / msg）
     */
    public static void markResult(HttpServletRequest request, int bizCode, String msg) {
        if (request == null) {
            return;
        }
        request.setAttribute(ATTR_BIZ_CODE, bizCode);
        if (msg != null && !msg.isBlank()) {
            request.setAttribute(ATTR_RESULT_MSG, truncate(msg.replaceAll("\\s+", " ").trim(), 250));
        }
    }

    /**
     * 记录未处理异常摘要（完整堆栈由 GlobalExceptionHandler 写入服务端日志文件）
     */
    public static void markError(HttpServletRequest request, Throwable e) {
        if (request == null || e == null) {
            return;
        }
        request.setAttribute(ATTR_ERROR_DETAIL, describeError(e));
    }

    /**
     * 异常 → 单行摘要（类名: 消息）
     */
    static String describeError(Throwable e) {
        String detail = e.getClass().getSimpleName();
        String msg = e.getMessage();
        if (msg != null && !msg.isBlank()) {
            detail += ": " + msg.replaceAll("\\s+", " ").trim();
        }
        return truncate(detail, 480);
    }

    static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
