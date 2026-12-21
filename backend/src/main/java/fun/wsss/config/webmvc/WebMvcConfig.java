package fun.wsss.config.webmvc;

import fun.wsss.config.interceptor.AdminInterceptor;
import fun.wsss.config.interceptor.AuditInterceptor;
import fun.wsss.config.interceptor.AuthInterceptor;
import fun.wsss.config.interceptor.RateLimitInterceptor;
import fun.wsss.config.webui.LanAddressService;
import fun.wsss.config.webui.WebUiAccessInterceptor;
import fun.wsss.web.config.service.SysConfigService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.ArrayList;
import java.util.List;

/**
 * Web MVC 配置
 *
 * @author Wsssfun
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${web.load-path}")
    private String loadPath;

    /** 允许跨域的前端地址，逗号分隔（库里的配置优先，见 {@link #corsConfigurationSource()}） */
    @Value("${web.cors.allowed-origins:http://localhost:8080,http://localhost:8081}")
    private String allowedOrigins;

    private final AuthInterceptor authInterceptor;
    private final AdminInterceptor adminInterceptor;
    private final RateLimitInterceptor rateLimitInterceptor;
    private final AuditInterceptor auditInterceptor;
    private final WebUiAccessInterceptor webUiAccessInterceptor;
    private final SysConfigService sysConfigService;

    public WebMvcConfig(AuthInterceptor authInterceptor,
                        AdminInterceptor adminInterceptor,
                        RateLimitInterceptor rateLimitInterceptor,
                        AuditInterceptor auditInterceptor,
                        WebUiAccessInterceptor webUiAccessInterceptor,
                        SysConfigService sysConfigService) {
        this.authInterceptor = authInterceptor;
        this.adminInterceptor = adminInterceptor;
        this.rateLimitInterceptor = rateLimitInterceptor;
        this.auditInterceptor = auditInterceptor;
        this.webUiAccessInterceptor = webUiAccessInterceptor;
        this.sysConfigService = sysConfigService;
    }

    /**
     * 把动态跨域配置挂到 CorsFilter（纯 MVC 不会自动使用 CorsConfigurationSource Bean）。
     *
     * <p>CorsFilter 每次请求都会回调 source.getCorsConfiguration(request)，
     * 因此在「连接设置」页改完 CORS 白名单后立即生效。
     *
     * @return 过滤器注册
     */
    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilterRegistration() {
        // 直接调用本类 @Bean 方法拿单例：容器里还有 mvcHandlerMappingIntrospector 也实现了
        // CorsConfigurationSource，按类型注入会有二义性
        FilterRegistrationBean<CorsFilter> registration =
                new FilterRegistrationBean<>(new CorsFilter(corsConfigurationSource()));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * 跨域配置：每次请求读取当前生效值，WebUI 连接设置页改完立即生效，不用重启。
     *
     * <p>库里的 {@code web.cors.allowedOrigins} 优先，取不到时回落到 application.yml。
     * 本项目用请求头 token 鉴权、不用 Cookie，所以关掉 allowCredentials。
     *
     * @return 跨域配置源
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        return request -> {
            CorsConfiguration config = new CorsConfiguration();
            List<String> origins = new ArrayList<>();
            String raw = null;
            try {
                raw = sysConfigService.getValue(LanAddressService.CFG_CORS_ORIGINS, "");
            } catch (Exception ignored) {
                // 数据表未就绪时回落 yml
            }
            if (raw == null || raw.isBlank()) {
                raw = allowedOrigins;
            }
            if (raw != null) {
                for (String item : raw.split(",")) {
                    String value = item.trim();
                    if (!value.isEmpty() && !origins.contains(value)) {
                        origins.add(value);
                    }
                }
            }
            if (origins.isEmpty()) {
                origins.add("http://localhost:8080");
            }
            config.setAllowedOrigins(origins);
            config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
            config.setAllowedHeaders(List.of("token", "Authorization", "Content-Type", "X-Client-Info"));
            config.setMaxAge(3600L);
            config.setAllowCredentials(false);
            return config;
        };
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
                        "/api/admin-account/**",
                        // v1.14 P0-01：数据管理接口此前未纳入本拦截器，导致「仅超管」形同虚设。
                        // access-info 是公开的部署诊断接口，保持排除。
                        "/api/webui/**"
                )
                .excludePathPatterns("/api/user/login", "/api/user/register",
                        "/api/webui/access-info");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/images/**")
                .addResourceLocations(loadPath);
    }
}
