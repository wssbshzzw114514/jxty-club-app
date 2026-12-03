package fun.wsss.config.webui;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 启动时在命令行打印 WebUI 与客户端连接地址。
 *
 * <p>启动脚本本身只负责拉起 Java；地址由服务端在拿到实际端口与网卡信息后输出，
 * 这样改端口或换机器时不会显示过期地址。</p>
 */
@Component
public class WebUiStartupReporter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WebUiStartupReporter.class);

    private final LanAddressService lanAddressService;

    public WebUiStartupReporter(LanAddressService lanAddressService) {
        this.lanAddressService = lanAddressService;
    }

    @Override
    public void run(ApplicationArguments args) {
        Map<String, Object> info = lanAddressService.accessInfo();
        log.info("============================================================");
        log.info(" Club Management WebUI");
        log.info(" Local WebUI      : {}", text(info.get("localUrl")));
        for (String url : stringList(info.get("lanUrls"))) {
            log.info(" LAN WebUI        : {}", url);
        }
        for (String endpoint : stringList(info.get("clientEndpoints"))) {
            log.info(" Client Address   : {}   (enter this in the mobile App)", endpoint);
        }
        String publicUrl = text(info.get("publicBaseUrl"));
        if (!publicUrl.isEmpty()) {
            log.info(" Public WebUI     : {}", publicUrl);
            log.info(" Public Client    : {}", text(info.get("publicClientEndpoint")));
        }
        if (stringList(info.get("lanUrls")).isEmpty() && publicUrl.isEmpty()) {
            log.info(" LAN address not detected. Set ADVERTISE_IPS in start.bat/start.sh if needed.");
        }
        log.info(" Bind / Port      : {} / {}", text(info.get("bindAddress")), text(info.get("port")));
        log.info(" WebUI Enabled    : {}", info.get("enabled"));
        log.info("============================================================");
    }

    @SuppressWarnings("unchecked")
    private List<String> stringList(Object value) {
        return value instanceof List ? (List<String>) value : List.of();
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
