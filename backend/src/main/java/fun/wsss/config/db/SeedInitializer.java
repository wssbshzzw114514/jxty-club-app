package fun.wsss.config.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

/**
 * 种子数据初始化（v1.10.2）
 *
 * <p>背景：v1.10.1 及之前 {@code spring.sql.init.data-locations} 配的是 {@code mode: always}，
 * 每次启动都会把 seed-admin / seed-clubs / seed-roster 重跑一遍。脚本虽然按
 * 「不存在才插入」写了幂等，但管理员在「数据管理」里**重置模块**后表就空了，
 * 一重启种子数据又全部灌回来 —— 表现为「格式化/清空的数据又都回来了」。
 *
 * <p>现在改为：
 * <ol>
 *   <li>启动时先看 {@code db_meta} 里有没有 {@code db.seed.done} 标记；</li>
 *   <li>没有标记时，再看库里是否已经是「用过的库」（有任意账号/社团/花名册/日志）；</li>
 *   <li>全新空库 → 执行种子脚本并写标记；老库升级 → 只写标记，不灌数据；</li>
 *   <li>重置数据不会清 {@code db_meta}，所以之后重启不会再灌。</li>
 * </ol>
 *
 * <p>确实需要重新灌种子时：停服务 → 删除 {@code data/club.mv.db} → 启动。
 * 也可以用环境变量 {@code DATA_LOCATIONS} 指定自己的种子文件（逗号分隔）。
 *
 * @author backend-dev（jxty-club-app v1.10.2）
 */
@Component
public class SeedInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedInitializer.class);

    /** 初始化标记键 */
    private static final String MARKER_KEY = "db.seed.done";

    /** 默认种子：初始管理员 + 社团档案 + 真实花名册 */
    private static final String DEFAULT_LOCATIONS =
            "file:./db/seed-admin.sql,file:./db/seed-clubs.sql,file:./db/seed-roster.sql";

    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ResourceLoader resourceLoader;
    private final boolean enabled;
    private final String dataLocations;

    public SeedInitializer(JdbcTemplate jdbcTemplate,
                           DataSource dataSource,
                           ResourceLoader resourceLoader,
                           @Value("${app.seed.enabled:true}") boolean enabled,
                           @Value("${DATA_LOCATIONS:}") String dataLocations) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
        this.resourceLoader = resourceLoader;
        this.enabled = enabled;
        this.dataLocations = dataLocations;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            log.info("[seed] app.seed.enabled=false，跳过种子初始化");
            return;
        }
        try {
            if (markerExists()) {
                log.info("[seed] 种子数据已初始化过（{}），跳过", MARKER_KEY);
                return;
            }
            if (databaseAlreadyUsed()) {
                writeMarker("skipped:existing-db");
                log.info("[seed] 检测到已有数据（升级库），不再灌入种子数据，仅写初始化标记");
                return;
            }
            List<String> locations = locations();
            log.info("[seed] 首次建库，开始执行种子脚本：{}", locations);
            for (String location : locations) {
                execute(location);
            }
            writeMarker("done");
            log.info("[seed] 种子数据初始化完成");
        } catch (Exception e) {
            // 种子失败不能阻止服务启动：管理员仍可手工建账号/导入花名册
            log.error("[seed] 种子数据初始化失败：{}", e.getMessage(), e);
        }
    }

    /** 是否已有初始化标记 */
    private boolean markerExists() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM db_meta WHERE meta_key = ?", Integer.class, MARKER_KEY);
            return count != null && count > 0;
        } catch (Exception e) {
            // db_meta 还没建出来（极早期的库）：按未初始化处理
            return false;
        }
    }

    /**
     * 库里是否已经有业务数据。
     *
     * <p>全新库在 schema 初始化后所有表都是空的；老库至少有一个超管账号。
     * 用「有任意账号 / 社团 / 花名册 / 日志」判定，避免把升级库当成新库重灌。
     */
    private boolean databaseAlreadyUsed() {
        return countAtLeastOne("sys_user") || countAtLeastOne("team")
                || countAtLeastOne("student_roster") || countAtLeastOne("audit_log");
    }

    private boolean countAtLeastOne(String table) {
        try {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
            return count != null && count > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private void writeMarker(String value) {
        // 方言中立：先 UPDATE，没有命中再 INSERT（H2/MySQL 都适用）
        int updated = jdbcTemplate.update(
                "UPDATE db_meta SET meta_value = ?, update_time = CURRENT_TIMESTAMP WHERE meta_key = ?",
                value, MARKER_KEY);
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO db_meta (meta_key, meta_value, update_time) VALUES (?, ?, CURRENT_TIMESTAMP)",
                    MARKER_KEY, value);
        }
    }

    private List<String> locations() {
        String raw = dataLocations == null || dataLocations.isBlank() ? DEFAULT_LOCATIONS : dataLocations;
        List<String> list = new ArrayList<>();
        for (String part : raw.split(",")) {
            String value = part.trim();
            if (!value.isEmpty()) {
                list.add(value);
            }
        }
        return list;
    }

    private void execute(String location) throws Exception {
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            log.warn("[seed] 找不到种子脚本 {}，跳过", location);
            return;
        }
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new org.springframework.core.io.support.EncodedResource(
                    resource, StandardCharsets.UTF_8), false, false,
                    ScriptUtils.DEFAULT_COMMENT_PREFIX, ScriptUtils.DEFAULT_STATEMENT_SEPARATOR,
                    ScriptUtils.DEFAULT_BLOCK_COMMENT_START_DELIMITER,
                    ScriptUtils.DEFAULT_BLOCK_COMMENT_END_DELIMITER);
        }
        log.info("[seed] 已执行 {}", location);
    }
}
