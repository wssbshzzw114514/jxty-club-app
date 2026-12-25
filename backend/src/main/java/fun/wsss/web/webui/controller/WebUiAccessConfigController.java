package fun.wsss.web.webui.controller;

import fun.wsss.config.AppVersion;
import fun.wsss.config.webui.LanAddressService;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.config.service.SysConfigService;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 连接设置（公网地址 / 对外 IP / 跨域来源）在线读写。
 *
 * <p>写入 {@code sys_config}，运行时由 {@link LanAddressService} 与跨域配置优先读取，
 * 改完立即生效、重启不丢；端口与监听地址由启动脚本决定，只能读不能在线改。
 */
@RestController
@RequestMapping("/api/webui")
public class WebUiAccessConfigController {

    private static final Pattern IPV4 = Pattern.compile(
            "^((25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)$");

    private final SysConfigService sysConfigService;
    private final LanAddressService lanAddressService;
    private final Environment environment;
    private final AppVersion appVersion;

    public WebUiAccessConfigController(SysConfigService sysConfigService,
                                       LanAddressService lanAddressService,
                                       Environment environment,
                                       AppVersion appVersion) {
        this.sysConfigService = sysConfigService;
        this.lanAddressService = lanAddressService;
        this.environment = environment;
        this.appVersion = appVersion;
    }

    /**
     * 读取连接配置（管理员）
     *
     * @return {publicBaseUrl, publicBaseUrlSource, advertiseIps, corsOrigins, port, bindAddress, version}
     */
    @GetMapping("/access-config")
    public ResultVo read(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("publicBaseUrl", lanAddressService.effectivePublicBaseUrl());
        data.put("publicBaseUrlSource", lanAddressService.publicBaseUrlSource());
        data.put("advertiseIps", splitList(lanAddressService.configValue(LanAddressService.CFG_ADVERTISE_IPS)));
        data.put("corsOrigins", effectiveCorsOrigins());
        data.put("port", environment.getProperty("server.port", "8888"));
        data.put("bindAddress", environment.getProperty("server.address", "0.0.0.0"));
        data.put("version", appVersion.version());
        data.put("needRestartFields", List.of("port", "bindAddress"));
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 保存在线可改的连接配置（管理员）
     *
     * @param body {publicBaseUrl?, advertiseIps?: [..], corsOrigins?: [..]}
     * @return 结果
     */
    @PutMapping("/access-config")
    public ResultVo save(@RequestBody(required = false) Map<String, Object> body,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        if (body == null) {
            return ResultUtils.error("参数不能为空", StatusCode.BAD_REQUEST);
        }
        Map<String, String> values = new LinkedHashMap<>();

        if (body.containsKey("publicBaseUrl")) {
            String url = text(body.get("publicBaseUrl"));
            if (!url.isEmpty() && !isValidBaseUrl(url)) {
                return ResultUtils.error("公网地址需以 http:// 或 https:// 开头，且包含主机名", StatusCode.BAD_REQUEST);
            }
            values.put(LanAddressService.CFG_PUBLIC_BASE_URL, url);
        }

        if (body.containsKey("advertiseIps")) {
            List<String> ips = toList(body.get("advertiseIps"));
            List<String> cleaned = new ArrayList<>();
            for (String ip : ips) {
                String value = ip.trim();
                if (value.isEmpty()) {
                    continue;
                }
                if (!IPV4.matcher(value).matches()) {
                    return ResultUtils.error("IP 格式不正确：" + value, StatusCode.BAD_REQUEST);
                }
                if (!cleaned.contains(value)) {
                    cleaned.add(value);
                }
            }
            values.put(LanAddressService.CFG_ADVERTISE_IPS, String.join(",", cleaned));
        }

        if (body.containsKey("corsOrigins")) {
            List<String> origins = toList(body.get("corsOrigins"));
            List<String> cleaned = new ArrayList<>();
            for (String origin : origins) {
                String value = origin.trim();
                if (value.isEmpty()) {
                    continue;
                }
                if (!"*".equals(value) && !isValidBaseUrl(value)) {
                    return ResultUtils.error("跨域来源需以 http:// 或 https:// 开头：" + value, StatusCode.BAD_REQUEST);
                }
                if (!cleaned.contains(value)) {
                    cleaned.add(value);
                }
            }
            values.put(LanAddressService.CFG_CORS_ORIGINS, String.join(",", cleaned));
        }

        if (values.isEmpty()) {
            return ResultUtils.error("没有需要保存的字段", StatusCode.BAD_REQUEST);
        }
        int count = sysConfigService.putValues(values);
        return ResultUtils.success("已保存 " + count + " 项，立即生效");
    }

    /**
     * 连接自检：由服务端自己去访问当前配置的公网地址（只测已保存的值，不接受任意 URL，避免 SSRF）
     *
     * @return {ok, url, status, elapsedMs, error}
     */
    @PostMapping("/access-check")
    public ResultVo check(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String base = lanAddressService.effectivePublicBaseUrl();
        Map<String, Object> data = new LinkedHashMap<>();
        if (base == null || base.isBlank()) {
            data.put("ok", false);
            data.put("url", "");
            data.put("error", "还没有配置公网地址");
            return ResultUtils.success("未配置公网地址", data);
        }
        String url = base.endsWith("/") ? base + "api/auth/providers" : base + "/api/auth/providers";
        data.put("url", url);
        // v2.1.3 P0-04：连接自检只访问公网地址，禁止内网/环回/元数据目标与非标准端口
        String ssrfError = publicTargetError(url);
        if (ssrfError != null) {
            data.put("ok", false);
            data.put("error", ssrfError);
            return ResultUtils.success("公网地址校验未通过", data);
        }
        long start = System.currentTimeMillis();
        try {
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(4))
                    .followRedirects(java.net.http.HttpClient.Redirect.NEVER)
                    .build();
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder(URI.create(url))
                    .timeout(java.time.Duration.ofSeconds(6))
                    .GET().build();
            java.net.http.HttpResponse<String> response = client.send(request,
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            data.put("status", response.statusCode());
            data.put("elapsedMs", System.currentTimeMillis() - start);
            data.put("ok", response.statusCode() >= 200 && response.statusCode() < 300);
            if (!Boolean.TRUE.equals(data.get("ok"))) {
                data.put("error", "HTTP " + response.statusCode());
            }
        } catch (Exception e) {
            data.put("ok", false);
            data.put("elapsedMs", System.currentTimeMillis() - start);
            data.put("error", e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "" : e.getMessage()));
        }
        return ResultUtils.success(Boolean.TRUE.equals(data.get("ok")) ? "公网可达" : "公网不可达", data);
    }

    private ResultVo checkAdmin(Integer isAdmin) {        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /** 跨域来源：库 > yml；都没有时给一个能自测的默认值 */
    private List<String> effectiveCorsOrigins() {
        String raw = "";
        try {
            raw = sysConfigService.getValue(LanAddressService.CFG_CORS_ORIGINS, "");
        } catch (Exception ignored) {
            // 回落到 yml
        }
        if (raw == null || raw.isBlank()) {
            raw = environment.getProperty("web.cors.allowed-origins", "");
        }
        List<String> list = splitList(raw);
        if (list.isEmpty()) {
            list.add("http://localhost:8080");
        }
        return list;
    }

    /** v2.1.3 P0-04：SSRF 防护——仅允许 http/https、80/443/8888 端口与公网目标 */
    public static String publicTargetError(String url) {
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return "仅允许 http 或 https 协议";
            }
            if (uri.getUserInfo() != null) {
                return "地址不允许携带用户名密码";
            }
            int port = uri.getPort();
            if (port != -1 && port != 80 && port != 443 && port != 8888) {
                return "仅允许 80、443 或 8888 端口的连接自检";
            }
            String host = uri.getHost();
            String hostError = publicHostError(host);
            if (hostError != null) {
                return hostError;
            }
            java.net.InetAddress[] addresses = java.net.InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return "无法解析公网地址";
            }
            for (java.net.InetAddress addr : addresses) {
                if (addr.isLoopbackAddress() || addr.isSiteLocalAddress()
                        || addr.isLinkLocalAddress() || addr.isAnyLocalAddress()
                        || addr.isMulticastAddress() || addr instanceof java.net.Inet6Address
                        && (addr.isSiteLocalAddress() || addr.getHostAddress().toLowerCase().startsWith("fc")
                        || addr.getHostAddress().toLowerCase().startsWith("fd"))) {
                    return "不允许访问内网、环回或链路本地地址";
                }
                String ip = addr.getHostAddress();
                if (ip.startsWith("169.254.") || ip.startsWith("100.64.") || ip.startsWith("0.")
                        || "0:0:0:0:0:0:0:1".equals(ip) || "::".equals(ip)) {
                    return "不允许访问保留网段或云元数据地址";
                }
            }
            return null;
        } catch (Exception e) {
            return "公网地址解析失败，无法执行连接自检";
        }
    }

    /** 仅做主机名/网段规则判断（不触发 DNS），供单测与自检复用 */
    public static String publicHostError(String host) {
        if (host == null || host.isBlank()) {
            return "公网地址缺少主机名";
        }
        String lower = host.toLowerCase();
        if ("localhost".equals(lower) || lower.endsWith(".localhost") || lower.endsWith(".local")) {
            return "不允许访问本机或内网主机";
        }
        return null;
    }

    private static boolean isValidBaseUrl(String value) {
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            if (scheme == null) {
                return false;
            }
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return false;
            }
            String host = uri.getHost();
            return host != null && !host.isBlank() && uri.getUserInfo() == null;
        } catch (Exception e) {
            return false;
        }
    }

    private static List<String> splitList(String value) {
        List<String> list = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return list;
        }
        for (String item : value.split(",")) {
            String trimmed = item.trim();
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        return list;
    }

    private static List<String> toList(Object raw) {
        List<String> list = new ArrayList<>();
        if (raw == null) {
            return list;
        }
        if (raw instanceof List<?> items) {
            for (Object item : items) {
                list.add(item == null ? "" : String.valueOf(item));
            }
            return list;
        }
        return splitList(String.valueOf(raw));
    }

    private static String text(Object raw) {
        return raw == null ? "" : String.valueOf(raw).trim();
    }
}
