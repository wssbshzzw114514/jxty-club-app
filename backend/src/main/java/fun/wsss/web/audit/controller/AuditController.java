package fun.wsss.web.audit.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import fun.wsss.config.AppVersion;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.audit.entity.AuditLog;
import fun.wsss.web.audit.service.AuditLogService;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 操作日志与故障诊断（仅管理员）
 *
 * <p>v2.1 在原有分页列表基础上补充：
 * <ul>
 *   <li>{@code GET /api/audit/list}：支持按结果（success/fail）筛选，返回业务码、失败原因、动作等；</li>
 *   <li>{@code GET /api/audit/logs}：查看服务端滚动日志文件尾部（默认 200 行，最多 1000 行）；</li>
 *   <li>{@code GET /api/audit/diagnostic}：下载诊断包 ZIP（服务端日志尾部 + 最近失败/全部操作记录 + 环境信息）。</li>
 * </ul>
 *
 * @author Wsssfun
 */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private static final Logger log = LoggerFactory.getLogger(AuditController.class);

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;
    private final AppVersion appVersion;

    /** 与 application.yml 的 logging.file.name 保持一致 */
    @Value("${logging.file.name:./logs/club-server.log}")
    private String logFilePath;

    public AuditController(AuditLogService auditLogService,
                           ObjectMapper objectMapper,
                           AppVersion appVersion) {
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
        this.appVersion = appVersion;
    }

    private static boolean isAdmin(Integer isAdmin) {
        return isAdmin != null && isAdmin == 1;
    }

    /**
     * 日志列表
     *
     * @param keyword     账号 / 路径 / 操作 / 结果消息关键字
     * @param method      HTTP 方法
     * @param result      结果筛选：success=成功，fail=失败，留空=全部
     * @param currentPage 页码
     * @param pageSize    每页条数（最大 200）
     * @param isAdmin     当前用户是否管理员
     * @return 分页结果
     */
    @GetMapping("/list")
    public ResultVo list(@RequestParam(required = false) String keyword,
                         @RequestParam(required = false) String method,
                         @RequestParam(required = false) String result,
                         @RequestParam(defaultValue = "1") Integer currentPage,
                         @RequestParam(defaultValue = "20") Integer pageSize,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (!isAdmin(isAdmin)) {
            return ResultUtils.error("只有管理员可以查看操作日志", StatusCode.FORBIDDEN);
        }
        int pageNo = currentPage == null || currentPage < 1 ? 1 : currentPage;
        int size = pageSize == null ? 20 : Math.min(Math.max(pageSize, 1), 200);
        Page<AuditLog> page = new Page<>(pageNo, size);
        QueryWrapper<AuditLog> query = new QueryWrapper<>();
        if (method != null && !method.isBlank()) {
            query.lambda().eq(AuditLog::getMethod, method.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            query.lambda().and(w -> w.like(AuditLog::getUsername, kw)
                    .or().like(AuditLog::getPath, kw)
                    .or().like(AuditLog::getAction, kw)
                    .or().like(AuditLog::getResultMsg, kw));
        }
        if ("fail".equalsIgnoreCase(result)) {
            // 失败：HTTP 状态码>=400，或业务返回码存在且不为 200（旧记录 biz_code 为空视为成功）
            query.lambda().and(w -> w.ge(AuditLog::getStatus, 400)
                    .or().ne(AuditLog::getBizCode, 200));
        } else if ("success".equalsIgnoreCase(result)) {
            query.lambda().lt(AuditLog::getStatus, 400)
                    .and(w -> w.isNull(AuditLog::getBizCode).or().eq(AuditLog::getBizCode, 200));
        }
        query.lambda().orderByDesc(AuditLog::getId);
        return ResultUtils.success("查询成功", auditLogService.page(page, query));
    }

    /**
     * 查看服务端日志文件尾部（排查故障时不用登录服务器）
     *
     * @param lines   读取行数（1~1000，默认 200）
     * @param isAdmin 当前用户是否管理员
     * @return 文件路径、是否存在、大小与尾部日志行
     */
    @GetMapping("/logs")
    public ResultVo logs(@RequestParam(defaultValue = "200") Integer lines,
                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        if (!isAdmin(isAdmin)) {
            return ResultUtils.error("只有管理员可以查看运行日志", StatusCode.FORBIDDEN);
        }
        int limit = lines == null ? 200 : Math.min(Math.max(lines, 1), 1000);
        return ResultUtils.success("查询成功", readLogTail(limit));
    }

    /**
     * 下载诊断包 ZIP：服务端日志尾部 + 最近操作/失败记录 + 版本与环境信息。
     * 可连同客户端诊断日志一起交给维护人员排查。
     */
    @GetMapping("/diagnostic")
    public void diagnostic(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin,
                           HttpServletResponse response) throws IOException {
        if (!isAdmin(isAdmin)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(
                    ResultUtils.error("只有管理员可以下载诊断包", StatusCode.FORBIDDEN)));
            return;
        }
        String stamp = LocalDateTime.now().format(STAMP);
        String filename = "club-diagnostic-" + stamp + ".zip";
        response.setContentType("application/zip");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        response.setHeader("X-Diagnostic-File", URLEncoder.encode(filename, StandardCharsets.UTF_8));

        Map<String, Object> env = new LinkedHashMap<>();
        env.put("serverVersion", appVersion.version());
        env.put("generatedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        Path logPath = Path.of(logFilePath).toAbsolutePath().normalize();
        env.put("logFile", logPath.toString());
        env.put("logExists", logPath.toFile().isFile());
        List<AuditLog> failed = recentLogs(300, true);
        List<AuditLog> recent = recentLogs(300, false);
        env.put("failedCount", failed.size());
        env.put("recentCount", recent.size());
        env.put("retentionNote", "操作记录保留天数见 security.audit.retention-days（默认 90 天）");

        try (ZipOutputStream zip = new ZipOutputStream(response.getOutputStream(), StandardCharsets.UTF_8)) {
            writeTextEntry(zip, "meta.json",
                    objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(env));
            Map<String, Object> tail = readLogTail(3000);
            Object lines = tail.get("lines");
            StringBuilder logText = new StringBuilder();
            if (!Boolean.TRUE.equals(tail.get("exists"))) {
                logText.append("(日志文件尚未生成或不存在: ").append(logPath).append(")\n");
            } else {
                logText.append("# 服务端日志尾部，文件: ").append(logPath).append('\n');
                if (lines instanceof List<?> list) {
                    for (Object item : list) {
                        logText.append(item).append('\n');
                    }
                }
            }
            writeTextEntry(zip, "server-log.txt", logText.toString());
            writeTextEntry(zip, "failed-operations.json",
                    objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(failed));
            writeTextEntry(zip, "recent-operations.json",
                    objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(recent));
        }
        log.info("管理员导出诊断包 file={}", filename);
    }

    private List<AuditLog> recentLogs(int limit, boolean failedOnly) {
        QueryWrapper<AuditLog> query = new QueryWrapper<>();
        if (failedOnly) {
            query.lambda().and(w -> w.ge(AuditLog::getStatus, 400)
                    .or().ne(AuditLog::getBizCode, 200));
        }
        query.lambda().orderByDesc(AuditLog::getId).last("LIMIT " + limit);
        List<AuditLog> rows = auditLogService.list(query);
        return rows == null ? new ArrayList<>() : rows;
    }

    private static void writeTextEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private Map<String, Object> readLogTail(int limit) {
        Map<String, Object> data = new LinkedHashMap<>();
        Path path = Path.of(logFilePath).toAbsolutePath().normalize();
        File file = path.toFile();
        boolean exists = file.isFile();
        data.put("file", path.toString());
        data.put("exists", exists);
        data.put("size", exists ? file.length() : 0L);
        List<String> tail = new ArrayList<>();
        if (exists) {
            try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                Deque<String> deque = new ArrayDeque<>();
                String line;
                while ((line = reader.readLine()) != null) {
                    deque.addLast(line);
                    if (deque.size() > limit) {
                        deque.removeFirst();
                    }
                }
                tail.addAll(deque);
            } catch (Exception e) {
                log.warn("读取服务端日志失败 file={}", path, e);
                data.put("error", "读取日志文件失败：" + e.getMessage());
            }
        }
        data.put("lines", tail);
        return data;
    }
}
