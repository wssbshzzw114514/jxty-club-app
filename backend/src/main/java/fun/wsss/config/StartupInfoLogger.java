package fun.wsss.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动信息日志：把版本、端口、数据库、日志文件位置写进首行，
 * 排查"现场跑的到底是哪一版、日志在哪"时一眼可见。
 *
 * @author Wsssfun
 */
@Component
public class StartupInfoLogger implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupInfoLogger.class);

    private final AppVersion appVersion;

    @Value("${server.port:8888}")
    private String port;

    @Value("${spring.datasource.url:}")
    private String dbUrl;

    @Value("${logging.file.name:}")
    private String logFile;

    public StartupInfoLogger(AppVersion appVersion) {
        this.appVersion = appVersion;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("服务启动完成 version={} port={} db={} logFile={}",
                appVersion.version(), port, maskJdbcCredential(dbUrl), logFile);
    }

    /** JDBC 地址如带 password= 参数则脱敏，避免日志泄露数据库口令 */
    static String maskJdbcCredential(String url) {
        if (url == null || url.isBlank()) {
            return "-";
        }
        return url.replaceAll("(?i)(password|pwd)=([^;&]*)", "$1=***");
    }
}
