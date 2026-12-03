package fun.wsss.config.webmvc;

import fun.wsss.config.interceptor.AdminInterceptor;
import fun.wsss.config.interceptor.AuditInterceptor;
import fun.wsss.config.interceptor.AuthInterceptor;
import fun.wsss.config.interceptor.RateLimitInterceptor;
import fun.wsss.config.webui.WebUiAccessInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC 配置
 *
 * @author Wsssfun
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${web.load-path}")
    private String loadPath;

    /** 允许跨域的前端地址，逗号分隔 */
    @Value("${web.cors.allowed-origins:http://localhost:8080,http://localhost:8081}")
    private String allowedOrigins;

    private final AuthInterceptor authInterceptor;
    private final AdminInterceptor adminInterceptor;
    private final RateLimitInterceptor rateLimitInterceptor;
    private final AuditInterceptor auditInterceptor;
    private final WebUiAccessInterceptor webUiAccessInterceptor;

    public WebMvcConfig(AuthInterceptor authInterceptor,
                        AdminInterceptor adminInterceptor,
                        RateLimitInterceptor rateLimitInterceptor,
                        AuditInterceptor auditInterceptor,
                        WebUiAccessInterceptor webUiAccessInterceptor) {
        this.authInterceptor = authInterceptor;
        this.adminInterceptor = adminInterceptor;
        this.rateLimitInterceptor = rateLimitInterceptor;
        this.auditInterceptor = auditInterceptor;
        this.webUiAccessInterceptor = webUiAccessInterceptor;
    }

    @Override
    public void addCorsMappings(CorsRegistry register) {
        // 只放行配置里的前端地址；本项目用请求头 token 鉴权、不用 Cookie，所以关掉 allowCredentials
        String[] origins = allowedOrigins.split(",");
        for (int i = 0; i < origins.length; i++) {
            origins[i] = origins[i].trim();
        }
        register.addMapping("/**")
                .allowedOrigins(origins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("token", "Authorization", "Content-Type")
                .maxAge(3600)
                .allowCredentials(false);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // WebUI 开关：WEBUI_ENABLED=false 时只关闭页面，不影响 /api/webui/access-info 诊断
        registry.addInterceptor(webUiAccessInterceptor)
                .addPathPatterns("/", "/index.html", "/app.js", "/app.css", "/webui", "/webui/**")
                .order(-10);

        // 限流最外层：先挡住刷接口的请求，后面的解析和查库都不用做了
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/api/**")
                .order(0);

        // 审计放在最外层：连被限流/鉴权拒绝的写请求也记下来，事后能查到"谁试过什么"
        registry.addInterceptor(auditInterceptor)
                .addPathPatterns("/api/**")
                .order(-1);

        // 公开接口由 AuthInterceptor 内部判断（这样公开接口也能解析登录身份）
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**");

        // 管理接口的写操作必须是管理员；成员模块除外（按记录归属判定）
        // v1.2 起追加花名册/教师/考勤/报表/配置/社团申请/审计与管理员账号，
        // 这些路径的写权限仍由各自 Controller 判定，拦截器只对「普通管理员」做模块权限校验
        registry.addInterceptor(adminInterceptor)
                .addPathPatterns(
                        "/api/user/**",
                        "/api/team/**",
                        "/api/team-apply/**",
                        "/api/category/**",
                        "/api/news/**",
                        "/api/upload/**",
                        "/api/stats/**",
                        "/api/roster/**",
                        "/api/teacher/**",
                        "/api/attendance/**",
                        "/api/report/**",
                        "/api/config/**",
                        "/api/audit/**",
                        "/api/admin-account/**"
                )
                .excludePathPatterns("/api/user/login", "/api/user/register");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/images/**")
                .addResourceLocations(loadPath);
    }
}
