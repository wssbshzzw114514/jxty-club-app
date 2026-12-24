package fun.wsss.web.report.task;

import fun.wsss.web.config.service.SysConfigService;
import fun.wsss.web.report.service.ReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;

import java.time.*;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 考勤报表定时任务
 *
 * <p>cron 表达式从 sys_config 的 report.cron 读取（默认 "0 0 2 * * *" 每天 02:00），
 * 每次触发前重新读取，改配置后无需重启。周期语义由 report.periodType 决定：
 * daily-每天（统计昨天）/ weekly-每周一（统计上周）/ monthly-每月1日（统计上月）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Configuration
@EnableScheduling
public class ReportScheduleConfig implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(ReportScheduleConfig.class);

    private static final String DEFAULT_CRON = "0 0 2 * * *";

    private final ReportService reportService;
    private final SysConfigService sysConfigService;

    public ReportScheduleConfig(ReportService reportService, SysConfigService sysConfigService) {
        this.reportService = reportService;
        this.sysConfigService = sysConfigService;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar taskRegistrar) {
        taskRegistrar.addTriggerTask(this::generateScheduled, triggerContext -> {
            String cron = sysConfigService.getValue("report.cron", DEFAULT_CRON);
            try {
                return new CronTrigger(cron).nextExecution(triggerContext);
            } catch (IllegalArgumentException e) {
                log.warn("report.cron 配置非法 [{}]，回退默认 {}", cron, DEFAULT_CRON);
                return new CronTrigger(DEFAULT_CRON).nextExecution(triggerContext);
            }
        });
    }

    /**
     * 定时生成：按 report.periodType 取上一周期
     */
    public void generateScheduled() {
        boolean enabled = Boolean.parseBoolean(
                sysConfigService.getValue("report.enabled", "true"));
        if (!enabled) {
            return;
        }
        String periodType = sysConfigService.getValue("report.periodType", "daily");
        Map<String, Date> period = lastPeriod(periodType);
        try {
            reportService.generate(period.get("from"), period.get("to"), periodType);
        } catch (Exception e) {
            // 定时任务不能让异常逃出线程，否则后续调度可能被取消
            log.error("定时生成考勤报表失败", e);
        }
    }

    /**
     * 计算上一统计周期
     *
     * @param periodType daily/weekly/monthly（其余按 daily 处理）
     * @return {from, to}
     */
    public static Map<String, Date> lastPeriod(String periodType) {
        // v2.1.2 S-15：周期日期固定按东八区计算，避免服务器在非东八区时日期错位
        LocalDate today = LocalDate.now(ZoneId.of("GMT+8"));
        LocalDate from;
        LocalDate to;
        switch (periodType == null ? "daily" : periodType) {
            case "weekly" -> {
                // 上周一到上周日
                LocalDate lastMonday = today.minusWeeks(1).with(DayOfWeek.MONDAY);
                from = lastMonday;
                to = lastMonday.plusDays(6);
            }
            case "monthly" -> {
                // 上月1日到月末
                LocalDate firstOfThisMonth = today.withDayOfMonth(1);
                from = firstOfThisMonth.minusMonths(1);
                to = firstOfThisMonth.minusDays(1);
            }
            default -> {
                from = today.minusDays(1);
                to = today.minusDays(1);
            }
        }
        ZoneId zone = ZoneId.of("GMT+8");
        Map<String, Date> period = new LinkedHashMap<>();
        period.put("from", Date.from(from.atStartOfDay(zone).toInstant()));
        period.put("to", Date.from(to.atTime(LocalTime.MAX).atZone(zone).toInstant()));
        return period;
    }
}
