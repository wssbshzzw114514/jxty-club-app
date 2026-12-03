package fun.wsss.config.webui;

import fun.wsss.config.AppVersion;
import fun.wsss.web.config.service.SysConfigService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 汇总当前服务可被访问的 IP / 端口信息。
 *
 * <p>WebUI 顶部和命令行启动横幅共用这里的结果，避免两处显示不一致。</p>
 */
@Service
public class LanAddressService {

    /** sys_config 中覆盖公网地址的键（WebUI 连接设置页可在线修改） */
    public static final String CFG_PUBLIC_BASE_URL = "web.access.publicBaseUrl";

    /** sys_config 中覆盖对外展示 IP 的键 */
    public static final String CFG_ADVERTISE_IPS = "web.access.advertiseIps";

    /** sys_config 中允许的跨域来源 */
    public static final String CFG_CORS_ORIGINS = "web.cors.allowedOrigins";

    private final Environment environment;
    private final WebUiAccessProperties properties;
    private final SysConfigService sysConfigService;
    private final AppVersion appVersion;

    public LanAddressService(Environment environment, WebUiAccessProperties properties,
                             SysConfigService sysConfigService, AppVersion appVersion) {
        this.environment = environment;
        this.properties = properties;
        this.sysConfigService = sysConfigService;
        this.appVersion = appVersion;
    }

    /**
     * 读取配置：库里的值优先，其次 application.yml / 环境变量
     *
     * @param key 配置键
     * @return 生效值（可能为空串）
     */
    public String configValue(String key) {
        try {
            String value = sysConfigService.getValue(key, "");
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        } catch (Exception ignored) {
            // 数据表未就绪等情况直接回落到 yml
        }
        return switch (key) {
            case CFG_PUBLIC_BASE_URL -> trimToEmpty(properties.getPublicBaseUrl());
            default -> "";
        };
    }

    /** 公网根地址的最终生效值（库 > yml）。 */
    public String effectivePublicBaseUrl() {
        return configValue(CFG_PUBLIC_BASE_URL);
    }

    /** 公网根地址来自哪里：db / yml / none。 */
    public String publicBaseUrlSource() {
        try {
            String value = sysConfigService.getValue(CFG_PUBLIC_BASE_URL, "");
            if (value != null && !value.isBlank()) {
                return "db";
            }
        } catch (Exception ignored) {
            // 忽略
        }
        return trimToEmpty(properties.getPublicBaseUrl()).isEmpty() ? "none" : "yml";
    }

    /** 无请求上下文时使用（命令行启动横幅）。 */
    public Map<String, Object> accessInfo() {
        return buildInfo(null);
    }

    /** 带请求上下文时使用（WebUI 接口），可展示当前实际访问地址。 */
    public Map<String, Object> accessInfo(HttpServletRequest request) {
        return buildInfo(request);
    }

    /** 推荐给客户端填写的地址；优先公网配置，其次第一块局域网网卡。 */
    public String primaryClientEndpoint() {
        Map<String, Object> info = accessInfo();
        String publicEndpoint = asText(info.get("publicClientEndpoint"));
        if (!publicEndpoint.isEmpty()) {
            return publicEndpoint;
        }
        return asText(info.get("recommendedClientEndpoint"));
    }

    private Map<String, Object> buildInfo(HttpServletRequest request) {
        String port = port();
        String bindAddress = bindAddress();
        List<String> lanIps = lanIps();

        List<String> lanUrls = new ArrayList<>();
        List<String> clientEndpoints = new ArrayList<>();
        for (String ip : lanIps) {
            lanUrls.add("http://" + ip + ":" + port + "/");
            clientEndpoints.add(ip + ":" + port);
        }

        String publicBaseUrl = effectivePublicBaseUrl();
        String publicClientEndpoint = endpointFromUrl(publicBaseUrl, port);
        String localUrl = "http://localhost:" + port + "/";

        String currentAccessUrl = request == null ? "" : currentAccessUrl(request);
        String currentClientEndpoint = currentAccessUrl.isEmpty()
                ? "" : endpointFromUrl(currentAccessUrl, port);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", properties.isEnabled());
        data.put("port", port);
        data.put("bindAddress", bindAddress);
        data.put("localUrl", localUrl);
        data.put("lanIps", lanIps);
        data.put("lanUrls", lanUrls);
        data.put("clientEndpoints", clientEndpoints);
        data.put("recommendedClientEndpoint", clientEndpoints.isEmpty() ? "" : clientEndpoints.get(0));
        data.put("publicBaseUrl", publicBaseUrl);
        data.put("publicClientEndpoint", publicClientEndpoint);
        data.put("currentAccessUrl", currentAccessUrl);
        data.put("currentClientEndpoint", currentClientEndpoint);
        data.put("addressSource", manualIps().isEmpty() ? "network-interfaces" : "ADVERTISE_IPS");
        data.put("publicBaseUrlSource", publicBaseUrlSource());
        data.put("version", appVersion.version());
        data.put("hint", buildHint(lanIps, publicBaseUrl, bindAddress));
        return data;
    }

    private String buildHint(List<String> lanIps, String publicBaseUrl, String bindAddress) {
        StringBuilder hint = new StringBuilder();
        if (!publicBaseUrl.isEmpty()) {
            hint.append("公网已配置 ").append(publicBaseUrl).append("；");
        }
        if (!lanIps.isEmpty()) {
            hint.append("手机/平板与电脑在同一 WiFi 时，在客户端填写上述局域网 IP:端口；");
        } else {
            hint.append("未自动发现局域网 IPv4，可在启动脚本设置 ADVERTISE_IPS；");
        }
        if (!"0.0.0.0".equals(bindAddress) && !"::".equals(bindAddress)) {
            hint.append("当前只绑定 ").append(bindAddress).append("，如需局域网访问请设置 SERVER_ADDRESS=0.0.0.0；");
        }
        hint.append("公网访问还需云服务器安全组/防火墙放行端口并建议配置 HTTPS 反向代理。");
        return hint.toString();
    }

    private String port() {
        String value = environment.getProperty("server.port");
        return value == null || value.isBlank() ? "8888" : value.trim();
    }

    private String bindAddress() {
        String value = environment.getProperty("server.address");
        return value == null || value.isBlank() ? "0.0.0.0" : value.trim();
    }

    /** 优先使用手动配置，否则自动枚举本机的局域网 IPv4。 */
    private List<String> lanIps() {
        List<String> manual = manualIps();
        return manual.isEmpty() ? detectLanIps() : manual;
    }

    private List<String> manualIps() {
        List<String> result = new ArrayList<>();
        List<String> configured = configuredIps();
        if (configured == null) {
            return result;
        }
        for (String raw : configured) {
            String ip = normalizeIp(raw);
            if (!ip.isEmpty() && !result.contains(ip)) {
                result.add(ip);
            }
        }
        return result;
    }

    /** 库里的 ADVERTISE_IPS 覆盖优先于 yml。 */
    private List<String> configuredIps() {
        try {
            String value = sysConfigService.getValue(CFG_ADVERTISE_IPS, "");
            if (value != null && !value.isBlank()) {
                return List.of(value.split(","));
            }
        } catch (Exception ignored) {
            // 回落 yml
        }
        return properties.getAdvertiseIps();
    }

    private List<String> detectLanIps() {
        List<String> result = new ArrayList<>();
        Map<String, Integer> penalties = new LinkedHashMap<>();
        try {
            var interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni == null || ni.isLoopback() || ni.isVirtual() || !ni.isUp()) {
                    continue;
                }
                int namePenalty = virtualNamePenalty(ni);
                for (InterfaceAddress ifaceAddress : ni.getInterfaceAddresses()) {
                    InetAddress address = ifaceAddress.getAddress();
                    if (!(address instanceof Inet4Address ipv4)) {
                        continue;
                    }
                    if (ipv4.isLoopbackAddress() || ipv4.isLinkLocalAddress()
                            || ipv4.isMulticastAddress() || !ipv4.isSiteLocalAddress()) {
                        continue;
                    }
                    String ip = ipv4.getHostAddress();
                    if (!result.contains(ip)) {
                        result.add(ip);
                        penalties.put(ip, namePenalty + (ip.endsWith(".1") ? 1 : 0));
                    }
                }
            }
        } catch (SocketException ignored) {
            // 网卡枚举失败时返回空列表，WebUI 会提示用 ADVERTISE_IPS 手动指定
        }
        result.sort(Comparator.<String>comparingInt(LanAddressService::ipPriority)
                .thenComparingInt(ip -> penalties.getOrDefault(ip, 0))
                .thenComparing(Comparator.naturalOrder()));
        return result;
    }

    /** VMware/VirtualBox/WSL/Docker 等虚拟网卡排在真实 WiFi/以太网之后。 */
    private int virtualNamePenalty(NetworkInterface ni) {
        String name = ((ni.getDisplayName() == null ? "" : ni.getDisplayName()) + " " +
                (ni.getName() == null ? "" : ni.getName())).toLowerCase();
        String[] markers = {"vmware", "virtual", "vbox", "hyper-v", "wsl", "docker", "veth", "tap", "tunnel"};
        for (String marker : markers) {
            if (name.contains(marker)) {
                return 3;
            }
        }
        return 0;
    }

    private static int ipPriority(String ip) {
        if (ip.startsWith("192.168.")) {
            return 0;
        }
        if (ip.startsWith("10.")) {
            return 1;
        }
        if (ip.matches("172\\.(1[6-9]|2\\d|3[01])\\..*")) {
            return 2;
        }
        return 3;
    }

    private String normalizeIp(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return "";
        }
        if (value.contains("://")) {
            try {
                String host = new URI(value).getHost();
                if (host != null) {
                    value = host;
                }
            } catch (Exception ignored) {
                // 继续用原字符串做简单清理
            }
        }
        int slash = value.indexOf('/');
        if (slash > 0) {
            value = value.substring(0, slash);
        }
        return value.trim();
    }

    private String endpointFromUrl(String url, String defaultPort) {
        if (url == null || url.isBlank()) {
            return "";
        }
        try {
            URI uri = new URI(url.trim());
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                return "";
            }
            int portNumber = uri.getPort();
            if (portNumber < 0) {
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                portNumber = switch (scheme) {
                    case "https" -> 443;
                    case "http" -> 80;
                    default -> parsePort(defaultPort);
                };
            }
            return host + ":" + portNumber;
        } catch (Exception ignored) {
            return "";
        }
    }

    private int parsePort(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return 8888;
        }
    }

    private String currentAccessUrl(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String query = request.getQueryString();
        String suffix = query == null ? "" : "?" + query;

        String forwardedHost = firstHeader(request.getHeader("X-Forwarded-Host"));
        if (!forwardedHost.isEmpty()) {
            String forwardedProto = firstHeader(request.getHeader("X-Forwarded-Proto"));
            String scheme = forwardedProto.isEmpty() ? request.getScheme() : forwardedProto;
            return scheme + "://" + forwardedHost + uri + suffix;
        }
        return request.getRequestURL() + suffix;
    }

    private String firstHeader(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.split(",")[0].trim();
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String asText(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
