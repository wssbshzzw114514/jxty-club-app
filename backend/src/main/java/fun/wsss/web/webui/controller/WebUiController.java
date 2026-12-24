package fun.wsss.web.webui.controller;

import fun.wsss.config.webui.LanAddressService;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import jakarta.servlet.http.HttpServletRequest;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * WebUI 公开信息接口。
 *
 * <p>不需要登录，WebUI 在未登录状态下也要能把客户端连接地址显示出来。</p>
 */
@RestController
@RequestMapping("/api/webui")
public class WebUiController {

    private final LanAddressService lanAddressService;

    public WebUiController(LanAddressService lanAddressService) {
        this.lanAddressService = lanAddressService;
    }

    /** 当前服务可被访问的 IP、端口、WebUI 地址与公网配置。 */
    @GetMapping("/access-info")
    public ResultVo accessInfo(HttpServletRequest request) {
        Map<String, Object> info = lanAddressService.accessInfo(request);
        Integer isAdmin = (Integer) request.getAttribute("isAdmin");
        if (isAdmin == null || isAdmin != 1) {
            // v2.1.2 S-15：未登录公开接口不暴露服务端版本号、当前访问地址与局域网 IP；保留 bindAddress
            Map<String, Object> safe = new LinkedHashMap<>(info);
            safe.remove("version");
            safe.remove("currentAccessUrl");
            safe.remove("currentClientEndpoint");
            safe.remove("lanIps");
            safe.remove("lanUrls");
            safe.remove("addressSource");
            safe.remove("publicBaseUrlSource");
            safe.remove("hint");
            String publicBaseUrl = safe.get("publicBaseUrl") == null
                    ? "" : String.valueOf(safe.get("publicBaseUrl"));
            if (publicBaseUrl.isBlank()) {
                safe.put("clientEndpoints", java.util.List.of());
                safe.put("recommendedClientEndpoint", "");
            }
            return ResultUtils.success("查询成功", safe);
        }
        return ResultUtils.success("查询成功", info);
    }
}
