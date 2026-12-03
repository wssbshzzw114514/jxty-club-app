package fun.wsss.config;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 服务端版本号来源。
 *
 * <p>交付包把 {@code VERSION.txt} 放在 {@code club-server.jar} 同级目录，服务启动时工作目录即该目录，
 * 因此优先读它；开发环境没有该文件时回落到 jar 清单里的 Implementation-Version，最后兜底 "dev"。
 */
@Component
public class AppVersion {

    private static final String UNKNOWN = "dev";

    private volatile String cached;

    /**
     * 当前服务端版本号（如 1.7.0）。
     *
     * @return 版本号；无法识别时返回 "dev"
     */
    public String version() {
        String value = cached;
        if (value != null) {
            return value;
        }
        synchronized (this) {
            if (cached == null) {
                cached = resolve();
            }
            return cached;
        }
    }

    private String resolve() {
        String fromFile = readVersionFile();
        if (!fromFile.isEmpty()) {
            return fromFile;
        }
        String fromManifest = AppVersion.class.getPackage() == null
                ? "" : AppVersion.class.getPackage().getImplementationVersion();
        if (fromManifest != null && !fromManifest.isBlank()) {
            return fromManifest.trim();
        }
        return UNKNOWN;
    }

    private String readVersionFile() {
        Path path = Path.of("VERSION.txt");
        if (!Files.isRegularFile(path)) {
            return "";
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8).trim();
            int lineBreak = text.indexOf('\n');
            if (lineBreak > 0) {
                text = text.substring(0, lineBreak).trim();
            }
            return text;
        } catch (IOException e) {
            return "";
        }
    }
}
