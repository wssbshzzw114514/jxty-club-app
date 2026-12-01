package fun.wsss.web.config.controller;

import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.config.entity.SysConfig;
import fun.wsss.web.config.service.SysConfigService;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 软件自定义配置控制器（管理员）
 *
 * <p>GET/PUT /api/config 全量读写 sys_config；
 * GET/PUT /api/config/report-schedule 报表周期配置（report.cron / report.periodType / report.enabled）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/config")
public class ConfigController {

    private final SysConfigService sysConfigService;
    private final fun.wsss.web.user.service.UserService userService;

    public ConfigController(SysConfigService sysConfigService,
                            fun.wsss.web.user.service.UserService userService) {
        this.sysConfigService = sysConfigService;
        this.userService = userService;
    }

    private ResultVo checkAdmin(Integer isAdmin) {
        if (isAdmin == null || isAdmin != 1) {
            return ResultUtils.error("没有权限执行该操作", StatusCode.FORBIDDEN);
        }
        return null;
    }

    /**
     * 管理员联系方式（登录用户可读，供学生"联系管理员成立社团"）
     *
     * <p>优先取 sys_config 的 admin.contact / admin.contactName；未配置时回落到第一个平台管理员的手机号。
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
     * 全部配置键值对（管理员）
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
            return ResultUtils.error("configs 参数格式不正确");
        }
        Map<String, Object> raw = (Map<String, Object>) configs;
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            values.put(entry.getKey(), entry.getValue() == null ? null : entry.getValue().toString());
        }
        int count = sysConfigService.putValues(values);
        return ResultUtils.success("已更新 " + count + " 项配置");
    }

    /**
     * 报表周期配置（管理员）
     *
     * @return {cron, periodType, enabled}
     */
    @GetMapping("/report-schedule")
    public ResultVo reportSchedule(@RequestAttribute(value = "isAdmin", required = false) Integer isAdmin) {
        ResultVo forbidden = checkAdmin(isAdmin);
        if (forbidden != null) {
            return forbidden;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("cron", sysConfigService.getValue("report.cron", "0 0 2 * * *"));
        data.put("periodType", sysConfigService.getValue("report.periodType", "daily"));
        data.put("enabled", Boolean.parseBoolean(sysConfigService.getValue("report.enabled", "true")));
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 更新报表周期配置（管理员）
     *
     * @param body    {cron?, periodType?, enabled?}
     * @param isAdmin 是否管理员（来自 token）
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
            return ResultUtils.error("参数不能为空");
        }
        Map<String, String> values = new LinkedHashMap<>();
        Object cron = body.get("cron");
        if (cron != null) {
            try {
                new org.springframework.scheduling.support.CronTrigger(cron.toString());
            } catch (IllegalArgumentException e) {
                return ResultUtils.error("cron 表达式不合法");
            }
            values.put("report.cron", cron.toString());
        }
        Object periodType = body.get("periodType");
        if (periodType != null) {
            String type = periodType.toString();
            if (!type.equals("daily") && !type.equals("weekly") && !type.equals("monthly")) {
                return ResultUtils.error("periodType 只能是 daily/weekly/monthly");
            }
            values.put("report.periodType", type);
        }
        Object enabled = body.get("enabled");
        if (enabled != null) {
            values.put("report.enabled", Boolean.parseBoolean(enabled.toString()) ? "true" : "false");
        }
        if (values.isEmpty()) {
            return ResultUtils.error("没有需要更新的字段");
        }
        int count = sysConfigService.putValues(values);
        return ResultUtils.success("已更新 " + count + " 项配置");
    }
}
