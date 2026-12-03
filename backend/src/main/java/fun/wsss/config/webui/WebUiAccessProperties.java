package fun.wsss.config.webui;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * WebUI 与客户端连接地址配置。
 *
 * <p>对应 application.yml 中的 {@code web.access.*}，用于控制在局域网/公网开放时
 * 对外展示的地址，以及是否启用内置 WebUI。</p>
 */
@Component
@ConfigurationProperties(prefix = "web.access")
public class WebUiAccessProperties {

    /** 是否启用内置 WebUI。 */
    private boolean enabled = true;

    /**
     * 公网访问根地址，例如 https://club.example.com 或 http://1.2.3.4:8888。
     * 配置后会同时出现在 WebUI 顶部和命令行启动横幅中。
     */
    private String publicBaseUrl = "";

    /**
     * 手动指定的局域网 IPv4 列表，逗号分隔。
     * 多网卡/容器环境下自动探测不准时可覆盖自动探测结果。
     */
    private List<String> advertiseIps = new ArrayList<>();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public List<String> getAdvertiseIps() {
        return advertiseIps;
    }

    public void setAdvertiseIps(List<String> advertiseIps) {
        this.advertiseIps = advertiseIps;
    }
}
