package fun.wsss.config.webui;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** 通过 WEBUI_ENABLED=false 可以关闭内置 WebUI 页面，接口诊断仍可用。 */
@Component
public class WebUiAccessInterceptor implements HandlerInterceptor {

    private final WebUiAccessProperties properties;

    public WebUiAccessInterceptor(WebUiAccessProperties properties) {
        this.properties = properties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!properties.isEnabled()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return false;
        }
        return true;
    }
}
