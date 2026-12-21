package fun.wsss.config.interceptor;

import fun.wsss.utils.ResultVo;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 审计响应增强：所有返回 {@link ResultVo} 的接口（含全局异常处理器返回的错误）在写出前，
 * 把业务码与提示写进审计上下文，便于操作日志区分成功 / 失败及失败原因。
 *
 * <p>只读取不修改响应体；非 ResultVo 响应（文件下载、二进制流）自动跳过。
 *
 * @author Wsssfun
 */
@RestControllerAdvice
public class AuditResponseAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return ResultVo.class.isAssignableFrom(returnType.getParameterType());
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof ResultVo<?> vo && request instanceof ServletServerHttpRequest servletRequest) {
            HttpServletRequest raw = servletRequest.getServletRequest();
            AuditContext.markResult(raw, vo.getCode(), vo.getMsg());
        }
        return body;
    }
}
