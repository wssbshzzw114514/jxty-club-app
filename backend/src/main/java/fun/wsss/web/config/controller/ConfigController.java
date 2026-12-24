package fun.wsss.web.config.controller;

import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.config.entity.SysConfig;
import fun.wsss.web.config.schema.ConfigSchemaCatalog;
import fun.wsss.web.config.service.SysConfigService;
import fun.wsss.web.report.service.ReportService;
import fun.wsss.web.report.task.ReportCronUtils;
import fun.wsss.web.report.task.ReportScheduleConfig;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 软件自定义配置控制器（管理员）
 *
 * <p>面向没有计算机基础的师生，配置分成两层：
 * <ul>
 *   <li>{@code GET /api/config/schema} 返回「分组 + 中文标签 + 控件类型 + 默认值」的目录，并合并当前值，
 *       前端据此直接渲染开关 / 下拉 / 数字 / 文本框；</li>
 *   <li>{@code PUT /api/config} 按目录校验后落库，未登记的老键也允许保存（不丢配置）。</li>
 * </ul>
 *
 * <p>报表周期不再暴露 cron：{@code GET/PUT /api/config/report-schedule} 只收发
 * 每天/每周/每月 + 周几或几号 + 时 + 分，cron 由服务端组装；另提供「立即生成一次」。
 *
 * @author backend-dev（jxty-club-app v1.9）
 */
@RestController
@RequestMapping("/api/config")
public class ConfigController {

    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final SysConfigService sysConfigService;
    private final fun.wsss.web.user.service.UserService userService;
    private final ReportService reportService;

    public ConfigController(SysConfigService sysConfigService,
                            fun.wsss.web.user.service.UserService userService,
                            ReportService reportService) {
        this.sysConfigService = sysConfigService;
        this.userService = userService;
        this.reportService = reportService;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /** 参数 / 业务校验不通过（前端只展示中文说明，不暴露技术细节） */
    private static ResultVo badRequest(String message) {
        return ResultUtils.error(message, StatusCode.BAD_REQUEST);
    }

    /**
     * v2.1.2 S-06：系统级键禁止通过通用配置接口改写，
     * 防止绕过 CORS / 定时任务 / JWT / 数据源等专项校验。
     */
    private static boolean isProtectedConfigKey(String key) {
        String lower = key == null ? "" : key.toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("web.") || lower.startsWith("security.")
                || lower.startsWith("jwt.") || lower.startsWith("spring.")
                || lower.startsWith("server.") || lower.startsWith("db.")
                || "report.cron".equals(lower);
    }

    /**
     * 管理员联系方式（登录用户可读，供学生"联系管理员成立社团"）
     *
     * <p>优先取 sys_config 的 admin.contact / admin.contactName；未配置时回落到第一个平台管理员的手机号。
     *
     * <p><b>v1.10 起仅作旧客户端兼容保留</b>：联系方式已经改成按角色分流——
     * 学生联系本社团指导教师/社长、教师与社长联系平台管理员，新客户端请改用
     * {@code GET /api/contact/for-me}（见 {@code ContactController}），
     * 系统配置里也不再提供「管理员手机号」这一项，避免让学生直接找超级管理员。
     *
     * @return {name, phone}
     */
    @GetMapping("/admin-contact")
    public ResultVo adminContact() {
        String phone = sysConfigService.getValue("admin.contact", "");
        String name = sysConfigService.getValue("admin.contactName", "社团管理员");
        if (phone == null || phone.isBlank()) {
            // 回落：找第一个平台管理员
            var admin = userService.lambdaQuery()
                    .eq(fun.wsss.web.user.entity.User::getIsAdmin, 1)
                    .eq(fun.wsss.web.user.entity.User::getStatus, 1)
                    .orderByAsc(fun.wsss.web.user.entity.User::getUserId)
                    .last("LIMIT 1")
                    .one();
            if (admin != null) {
                phone = admin.getPhone();
                if (name == null || name.isBlank() || "社团管理员".equals(name)) {
                    name = admin.getNickname() == null ? name : admin.getNickname();
                }
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        data.put("phone", phone == null ? "" : phone);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 全部配置键值对（管理员，兼容老接口）
     *
     * @return 配置列表
     */
    @GetMapping
    public ResultVo all(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        List<SysConfig> list = sysConfigService.list();
        return ResultUtils.success("查询成功", list);
    }

    /**
     * 配置目录 + 当前值（管理员）
     *
     * <p>返回值里 groups 只含前端要渲染的项（hidden 的已过滤），unknown 是库里有、目录未登记的老键，
     * 保证任何一项配置都有编辑入口，不会出现「找不到改的地方」。
     *
     * @param isAdmin 是否管理员
     * @return {groups, unknown, updatedAt}
     */
    @GetMapping("/schema")
    public ResultVo schema(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Map<String, String> stored = new LinkedHashMap<>();
        String updatedAt = null;
        for (SysConfig cfg : sysConfigService.list()) {
            stored.put(cfg.getCfgKey(), cfg.getCfgValue());
            if (cfg.getUpdateTime() != null) {
                String text = cfg.getUpdateTime().toString();
                if (updatedAt == null || text.compareTo(updatedAt) > 0) {
                    updatedAt = text;
                }
            }
        }

        List<Map<String, Object>> groups = new ArrayList<>();
        Set<String> known = new LinkedHashSet<>();
        for (ConfigSchemaCatalog.Group group : ConfigSchemaCatalog.groups()) {
            List<Map<String, Object>> items = new ArrayList<>();
            for (ConfigSchemaCatalog.Item item : group.getItems()) {
                known.add(item.getKey());
                if (item.isHidden()) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("key", item.getKey());
                row.put("label", item.getLabel());
                row.put("type", item.getType());
                row.put("placeholder", item.getPlaceholder());
                row.put("hint", item.getHint());
                row.put("required", item.isRequired());
                row.put("min", item.getMin());
                row.put("max", item.getMax());
                row.put("options", item.getOptions());
                row.put("defaultValue", item.getDefaultValue());
                String value = stored.get(item.getKey());
                row.put("value", value == null ? item.getDefaultValue() : value);
                row.put("changed", value != null && !value.equals(item.getDefaultValue()));
                items.add(row);
            }
            if (items.isEmpty()) {
                continue;
            }
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("key", group.getKey());
            node.put("name", group.getName());
            node.put("description", group.getDescription());
            node.put("items", items);
            groups.add(node);
        }

        List<Map<String, Object>> unknown = new ArrayList<>();
        for (SysConfig cfg : sysConfigService.list()) {
            if (known.contains(cfg.getCfgKey())) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("key", cfg.getCfgKey());
            row.put("value", cfg.getCfgValue());
            row.put("remark", cfg.getRemark());
            row.put("updateTime", cfg.getUpdateTime());
            unknown.add(row);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("groups", groups);
        data.put("unknown", unknown);
        data.put("updatedAt", updatedAt);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 批量更新配置（管理员）
     *
     * @param body    {configs:{key:value}}
     * @param isAdmin 是否管理员（来自 token）
     * @return 结果
     */
    @PutMapping
    @SuppressWarnings("unchecked")
    public ResultVo update(@RequestBody Map<String, Object> body,
                           @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Object configs = body == null ? null : body.get("configs");
        if (!(configs instanceof Map)) {
            return badRequest("configs 参数格式不正确");
        }
        Map<String, Object> raw = (Map<String, Object>) configs;
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim();
            if (key.isEmpty()) {
                return badRequest("配置键不能为空");
            }
            if (isProtectedConfigKey(key)) {
                return badRequest("系统级配置项不允许在通用配置中修改：" + key);
            }
            String value = entry.getValue() == null ? "" : entry.getValue().toString();
            String error = ConfigSchemaCatalog.validate(key, value);
            if (error != null) {
                return badRequest(error);
            }
            values.put(key, value);
        }
        if (values.isEmpty()) {
            return badRequest("没有需要保存的配置");
        }
        int count = sysConfigService.putValues(values);
        return ResultUtils.success("已保存 " + count + " 项配置");
    }

    /**
     * 恢复默认值（管理员）
     *
     * @param body    {keys:[...]}，为空表示恢复目录内全部项
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PostMapping("/reset")
    public ResultVo reset(@RequestBody(required = false) Map<String, Object> body,
                          @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Map<String, String> defaults = ConfigSchemaCatalog.defaults();
        Object rawKeys = body == null ? null : body.get("keys");
        Map<String, String> values = new LinkedHashMap<>();
        if (rawKeys instanceof List<?> list && !list.isEmpty()) {
            for (Object key : list) {
                String k = key == null ? "" : key.toString().trim();
                if (defaults.containsKey(k)) {
                    values.put(k, defaults.get(k));
                }
            }
        } else {
            values.putAll(defaults);
        }
        // 报表 cron 有联动，系统级配置交给专项接口维护，这里不重置
        values.keySet().removeIf(ConfigController::isProtectedConfigKey);
        if (values.isEmpty()) {
            return badRequest("没有可恢复默认值的配置项");
        }
        int count = sysConfigService.putValues(values);
        return ResultUtils.success("已恢复 " + count + " 项默认设置");
    }

    /* ===================== 报表自动生成（图形化） ===================== */

    /**
     * 报表自动生成设置（管理员）
     *
     * <p>只返回图形化字段：频率 / 周几或几号 / 时 / 分 + 下次执行时间（人话），不含需要手写的内容。
     *
     * @param isAdmin 是否管理员
     * @return 见方法实现
     */
    @GetMapping("/report-schedule")
    public ResultVo reportSchedule(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        boolean enabled = Boolean.parseBoolean(sysConfigService.getValue("report.enabled", "true"));
        String cron = sysConfigService.getValue("report.cron", ReportCronUtils.DEFAULT_CRON);
        String periodType = sysConfigService.getValue("report.periodType", "daily");

        Map<String, Object> parsed = ReportCronUtils.parse(cron);
        String frequency = String.valueOf(parsed.get("frequency"));
        int dayOfWeek = toInt(parsed.get("dayOfWeek"), 1);
        int dayOfMonth = toInt(parsed.get("dayOfMonth"), 1);
        int hour = toInt(parsed.get("hour"), 2);
        int minute = toInt(parsed.get("minute"), 0);
        boolean simple = Boolean.TRUE.equals(parsed.get("simple"));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("enabled", enabled);
        data.put("cron", cron);
        data.put("simple", simple);
        data.put("frequency", frequency);
        data.put("periodType", periodType);
        data.put("dayOfWeek", dayOfWeek);
        data.put("dayOfMonth", dayOfMonth);
        data.put("hour", hour);
        data.put("minute", minute);
        data.put("description", ReportCronUtils.describe(frequency, dayOfWeek, dayOfMonth, hour, minute));
        data.put("periodText", ReportCronUtils.periodText(periodType));
        data.put("nextRuns", ReportCronUtils.nextRuns(cron, 3));

        Map<String, Date> last = ReportScheduleConfig.lastPeriod(periodType);
        Map<String, String> lastPeriod = new LinkedHashMap<>();
        lastPeriod.put("from", HUMAN.format(toLocal(last.get("from"))));
        lastPeriod.put("to", HUMAN.format(toLocal(last.get("to"))));
        data.put("lastPeriod", lastPeriod);
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 更新报表自动生成设置（管理员）
     *
     * <p>推荐只传图形化字段；兼容老客户端直接传 cron（会被反解成图形化字段校验）。
     *
     * @param body    {enabled?, frequency?, dayOfWeek?, dayOfMonth?, hour?, minute?, cron?}
     * @param isAdmin 是否管理员
     * @return 结果
     */
    @PutMapping("/report-schedule")
    public ResultVo updateReportSchedule(@RequestBody Map<String, Object> body,
                                         @RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        if (body == null) {
            return badRequest("参数不能为空");
        }
        Map<String, String> values = new LinkedHashMap<>();

        Object enabled = body.get("enabled");
        if (enabled != null) {
            values.put("report.enabled", Boolean.parseBoolean(enabled.toString()) ? "true" : "false");
        }

        String cron;
        if (body.containsKey("frequency")) {
            String frequency = body.get("frequency") == null ? "daily" : body.get("frequency").toString();
            if (!Set.of("daily", "weekly", "monthly").contains(frequency)) {
                return badRequest("生成频率只能是每天、每周或每月");
            }
            Integer hour = toInteger(body.get("hour"));
            Integer minute = toInteger(body.get("minute"));
            Integer dayOfWeek = toInteger(body.get("dayOfWeek"));
            Integer dayOfMonth = toInteger(body.get("dayOfMonth"));
            if (hour == null || hour < 0 || hour > 23) {
                return badRequest("生成时间「时」要填 0 到 23 之间的整数");
            }
            if (minute == null || minute < 0 || minute > 59) {
                return badRequest("生成时间「分」要填 0 到 59 之间的整数");
            }
            if ("weekly".equals(frequency) && (dayOfWeek == null || dayOfWeek < 1 || dayOfWeek > 7)) {
                return badRequest("请选择星期几（周一至周日）");
            }
            if ("monthly".equals(frequency) && (dayOfMonth == null || dayOfMonth < 1 || dayOfMonth > 28)) {
                return badRequest("每月生成请选择 1 到 28 号（避免月末缺号）");
            }
            cron = ReportCronUtils.build(frequency, dayOfWeek, dayOfMonth, hour, minute);
            values.put("report.periodType", ReportCronUtils.periodTypeOf(frequency));
            values.put("report.cron", cron);
        } else {
            Object rawCron = body.get("cron");
            Object periodType = body.get("periodType");
            // 统计周期单独校验：只改周期（不动生成时间）也要拒绝非法取值
            String normalizedPeriod = null;
            if (periodType != null) {
                normalizedPeriod = periodType.toString();
                if (!Set.of("daily", "weekly", "monthly").contains(normalizedPeriod)) {
                    return badRequest("统计周期只能是每天、每周或每月");
                }
            }
            if (rawCron == null) {
                if (normalizedPeriod != null) {
                    values.put("report.periodType", normalizedPeriod);
                }
                if (values.isEmpty()) {
                    return badRequest("没有需要更新的内容");
                }
                int count = sysConfigService.putValues(values);
                return ResultUtils.success("已保存 " + count + " 项设置");
            }
            cron = rawCron.toString().trim();
            try {
                org.springframework.scheduling.support.CronExpression.parse(cron);
            } catch (IllegalArgumentException e) {
                return badRequest("生成时间设置有误，请重新选择频率与时间");
            }
            values.put("report.cron", cron);
            if (normalizedPeriod != null) {
                values.put("report.periodType", normalizedPeriod);
            }
        }
        int count = sysConfigService.putValues(values);
        return ResultUtils.success("已保存 " + count + " 项设置");
    }

    /**
     * 立即生成一次考勤报表（管理员）
     *
     * <p>按当前周期设置取「上一个周期」生成，用于补报表 / 验证设置是否生效。
     *
     * @param isAdmin 是否管理员
     * @return 生成结果摘要
     */
    @PostMapping("/report-schedule/run-now")
    public ResultVo runReportNow(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        String periodType = sysConfigService.getValue("report.periodType", "daily");
        Map<String, Date> period = ReportScheduleConfig.lastPeriod(periodType);
        Map<String, Object> result;
        try {
            result = reportService.generate(period.get("from"), period.get("to"), periodType);
        } catch (Exception e) {
            return ResultUtils.error("生成失败，请稍后重试；如持续失败请联系技术支持");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("periodType", periodType);
        data.put("periodText", ReportCronUtils.periodText(periodType));
        data.put("from", HUMAN.format(toLocal(period.get("from"))));
        data.put("to", HUMAN.format(toLocal(period.get("to"))));
        data.put("generated", result == null ? 0 : result.get("generated"));
        data.put("teams", result == null ? List.of() : result.get("teams"));
        int generated = result == null || result.get("generated") == null ? 0
                : toInt(result.get("generated"), 0);
        return ResultUtils.success("已为「" + ReportCronUtils.periodText(periodType) + "」生成 "
                + generated + " 份报表", data);
    }

    /* ===================== 工具方法 ===================== */

    private static Integer toInteger(Object value) {
        if (value == null || value.toString().isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int toInt(Object value, int fallback) {
        Integer parsed = toInteger(value);
        return parsed == null ? fallback : parsed;
    }

    private static LocalDateTime toLocal(Date date) {
        if (date == null) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(date.toInstant(), java.time.ZoneId.of("GMT+8"));
    }
}
