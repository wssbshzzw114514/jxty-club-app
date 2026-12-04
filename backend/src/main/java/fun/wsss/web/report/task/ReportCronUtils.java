package fun.wsss.web.report.task;

import org.springframework.scheduling.support.CronExpression;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表生成周期工具
 *
 * <p>面向没有计算机基础的师生：页面上只让用户选「每天 / 每周 / 每月 + 周几或几号 + 时 + 分」，
 * 由本类负责组装成 cron 表达式；读取时再把简单 cron 反解回这些字段，
 * 保证界面上永远不会出现 cron 原文。
 *
 * @author backend-dev（jxty-club-app v1.9）
 */
public final class ReportCronUtils {

    public static final String DEFAULT_CRON = "0 0 2 * * *";

    /** 1=周一 … 7=周日（同时用于 cron 的英文缩写，兼容性最好） */
    public static final String[] WEEK_CRON = {"MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"};
    public static final String[] WEEK_NAMES = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};

    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private ReportCronUtils() {
    }

    /**
     * 组装 cron（6 段：秒 分 时 日 月 周）
     *
     * @param frequency  daily / weekly / monthly
     * @param dayOfWeek  周几（1=周一 … 7=周日），weekly 时生效
     * @param dayOfMonth 几号（1-28），monthly 时生效
     * @param hour       时（0-23）
     * @param minute     分（0-59）
     * @return cron 表达式
     */
    public static String build(String frequency, Integer dayOfWeek, Integer dayOfMonth,
                               Integer hour, Integer minute) {
        int h = clamp(hour == null ? 2 : hour, 0, 23);
        int m = clamp(minute == null ? 0 : minute, 0, 59);
        String freq = frequency == null ? "daily" : frequency;
        return switch (freq) {
            case "weekly" -> String.format("0 %d %d * * %s", m, h,
                    WEEK_CRON[clamp(dayOfWeek == null ? 1 : dayOfWeek, 1, 7) - 1]);
            case "monthly" -> String.format("0 %d %d %d * *", m, h,
                    clamp(dayOfMonth == null ? 1 : dayOfMonth, 1, 28));
            default -> String.format("0 %d %d * * *", m, h);
        };
    }

    /**
     * 周期类型 → 统计周期语义（与 ReportScheduleConfig 一致）
     *
     * @param frequency daily / weekly / monthly
     * @return 统计周期
     */
    public static String periodTypeOf(String frequency) {
        if ("weekly".equals(frequency) || "monthly".equals(frequency)) {
            return frequency;
        }
        return "daily";
    }

    /**
     * cron → 图形化字段
     *
     * <p>只反解本类能生成的「简单」cron（秒固定为 0）。复杂表达式返回 simple=false，
     * 前端会提示用户用图形化方式重新设置一次即可。
     *
     * @param cron cron 表达式
     * @return {simple, frequency, dayOfWeek, dayOfMonth, hour, minute}
     */
    public static Map<String, Object> parse(String cron) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("simple", false);
        data.put("frequency", "daily");
        data.put("dayOfWeek", 1);
        data.put("dayOfMonth", 1);
        data.put("hour", 2);
        data.put("minute", 0);
        if (cron == null || cron.isBlank()) {
            return data;
        }
        String[] parts = cron.trim().split("\\s+");
        if (parts.length != 6) {
            return data;
        }
        try {
            Integer minute = parseInt(parts[1]);
            Integer hour = parseInt(parts[2]);
            if (minute == null || hour == null) {
                return data;
            }
            data.put("minute", minute);
            data.put("hour", hour);
            String dom = parts[3];
            String dow = parts[5];
            if ("*".equals(dom) && "*".equals(dow)) {
                data.put("simple", true);
                data.put("frequency", "daily");
            } else if ("*".equals(dom) && !"*".equals(dow) && !"?".equals(dow)) {
                Integer week = weekIndex(dow);
                if (week == null) {
                    return data;
                }
                data.put("simple", true);
                data.put("frequency", "weekly");
                data.put("dayOfWeek", week);
            } else if ("*".equals(dow) && !"*".equals(dom)) {
                Integer day = parseInt(dom);
                if (day == null || day < 1 || day > 28) {
                    return data;
                }
                data.put("simple", true);
                data.put("frequency", "monthly");
                data.put("dayOfMonth", day);
            }
        } catch (RuntimeException e) {
            return data;
        }
        return data;
    }

    /**
     * 人话描述，例如「每天 02:00」「每周一 07:30」「每月 1 日 03:00」
     *
     * @param frequency  周期
     * @param dayOfWeek  周几
     * @param dayOfMonth 几号
     * @param hour       时
     * @param minute     分
     * @return 中文说明
     */
    public static String describe(String frequency, Integer dayOfWeek, Integer dayOfMonth,
                                  Integer hour, Integer minute) {
        int h = clamp(hour == null ? 2 : hour, 0, 23);
        int m = clamp(minute == null ? 0 : minute, 0, 59);
        String time = String.format("%02d:%02d", h, m);
        String freq = frequency == null ? "daily" : frequency;
        return switch (freq) {
            case "weekly" -> "每周" + WEEK_NAMES[clamp(dayOfWeek == null ? 1 : dayOfWeek, 1, 7) - 1].substring(1)
                    + " " + time;
            case "monthly" -> "每月 " + clamp(dayOfMonth == null ? 1 : dayOfMonth, 1, 28) + " 日 " + time;
            default -> "每天 " + time;
        };
    }

    /**
     * 统计区间的人话描述（配合 periodType）
     *
     * @param periodType daily / weekly / monthly
     * @return 中文说明
     */
    public static String periodText(String periodType) {
        return switch (periodType == null ? "daily" : periodType) {
            case "weekly" -> "上周一至上周日";
            case "monthly" -> "上月 1 日至月末";
            default -> "前一天";
        };
    }

    /**
     * 未来若干次执行时间
     *
     * @param cron  cron 表达式
     * @param count 次数（1-10）
     * @return 列表，每项 {time, text}
     */
    public static List<Map<String, String>> nextRuns(String cron, int count) {
        List<Map<String, String>> result = new ArrayList<>();
        CronExpression expression;
        try {
            expression = CronExpression.parse(cron == null || cron.isBlank() ? DEFAULT_CRON : cron);
        } catch (IllegalArgumentException e) {
            return result;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cursor = now;
        for (int i = 0; i < Math.max(1, Math.min(count, 10)); i++) {
            LocalDateTime next = expression.next(cursor);
            if (next == null) {
                break;
            }
            Map<String, String> row = new LinkedHashMap<>();
            row.put("time", next.format(HUMAN));
            row.put("text", relative(now, next));
            result.add(row);
            cursor = next;
        }
        return result;
    }

    /** 相对时间：约 6 小时后 / 约 25 分钟后 */
    private static String relative(LocalDateTime now, LocalDateTime next) {
        Duration duration = Duration.between(now, next);
        long minutes = duration.toMinutes();
        if (minutes < 1) {
            return "不到 1 分钟后";
        }
        if (minutes < 60) {
            return "约 " + minutes + " 分钟后";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return "约 " + hours + " 小时后";
        }
        long days = hours / 24;
        long restHours = hours % 24;
        return restHours == 0 ? "约 " + days + " 天后" : "约 " + days + " 天 " + restHours + " 小时后";
    }

    private static Integer weekIndex(String raw) {
        String value = raw.trim().toUpperCase();
        for (int i = 0; i < WEEK_CRON.length; i++) {
            if (WEEK_CRON[i].equals(value)) {
                return i + 1;
            }
        }
        Integer n = parseInt(value);
        if (n == null) {
            return null;
        }
        // cron 习惯：0 或 7 表示周日
        if (n == 0 || n == 7) {
            return 7;
        }
        if (n >= 1 && n <= 6) {
            return n;
        }
        return null;
    }

    private static Integer parseInt(String raw) {
        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
