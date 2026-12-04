package fun.wsss.web.config.schema;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 系统配置项目录（schema）
 *
 * <p>面向没有计算机基础的师生：每个配置项都带分组、中文标签、说明、控件类型、默认值与可选项，
 * 前端据此渲染成开关 / 下拉 / 数字 / 文本框，不再让用户直接面对「cfg_key + cfg_value」键值对。
 *
 * <p>目录只描述「有哪些配置、怎么校验」，值仍然存 sys_config（db &gt; application.yml）。
 * 目录里没有、但库里已经存在的键不会丢，接口会放在 unknown 里回给前端单独编辑。
 *
 * @author backend-dev（jxty-club-app v1.9）
 */
public final class ConfigSchemaCatalog {

    /** 单行文本 */
    public static final String TYPE_TEXT = "text";
    /** 多行文本 */
    public static final String TYPE_TEXTAREA = "textarea";
    /** 开关（true / false） */
    public static final String TYPE_SWITCH = "switch";
    /** 整数（配合 min / max） */
    public static final String TYPE_NUMBER = "number";
    /** 下拉单选（配合 options） */
    public static final String TYPE_SELECT = "select";

    private static final List<Group> GROUPS = buildGroups();

    private ConfigSchemaCatalog() {
    }

    /* ===================== 数据结构 ===================== */

    /** 下拉选项 */
    public static final class Option {
        private final String value;
        private final String label;

        public Option(String value, String label) {
            this.value = value;
            this.label = label;
        }

        public String getValue() {
            return value;
        }

        public String getLabel() {
            return label;
        }
    }

    /** 一个配置项 */
    public static final class Item {
        private final String key;
        private final String label;
        private final String type;
        private String defaultValue = "";
        private String placeholder = "";
        private String hint = "";
        private boolean required;
        private boolean hidden;
        private boolean sensitive;
        private Integer min;
        private Integer max;
        private List<Option> options = List.of();

        private Item(String key, String label, String type) {
            this.key = key;
            this.label = label;
            this.type = type;
        }

        public String getKey() {
            return key;
        }

        public String getLabel() {
            return label;
        }

        public String getType() {
            return type;
        }

        public String getDefaultValue() {
            return defaultValue;
        }

        public String getPlaceholder() {
            return placeholder;
        }

        public String getHint() {
            return hint;
        }

        public boolean isRequired() {
            return required;
        }

        public boolean isHidden() {
            return hidden;
        }

        public boolean isSensitive() {
            return sensitive;
        }

        public Integer getMin() {
            return min;
        }

        public Integer getMax() {
            return max;
        }

        public List<Option> getOptions() {
            return options;
        }
    }

    /** 一个分组 */
    public static final class Group {
        private final String key;
        private final String name;
        private final String description;
        private final List<Item> items;

        private Group(String key, String name, String description, List<Item> items) {
            this.key = key;
            this.name = name;
            this.description = description;
            this.items = items;
        }

        public String getKey() {
            return key;
        }

        public String getName() {
            return name;
        }

        public String getDescription() {
            return description;
        }

        public List<Item> getItems() {
            return items;
        }
    }

    /* ===================== 目录定义 ===================== */

    private static Item text(String key, String label, String defaultValue) {
        Item item = new Item(key, label, TYPE_TEXT);
        item.defaultValue = defaultValue;
        return item;
    }

    private static Item textarea(String key, String label, String defaultValue) {
        Item item = new Item(key, label, TYPE_TEXTAREA);
        item.defaultValue = defaultValue;
        return item;
    }

    private static Item toggle(String key, String label, boolean defaultValue) {
        Item item = new Item(key, label, TYPE_SWITCH);
        item.defaultValue = defaultValue ? "true" : "false";
        item.options = List.of(new Option("true", "开启"), new Option("false", "关闭"));
        return item;
    }

    private static Item hint(Item item, String hint) {
        item.hint = hint;
        return item;
    }

    private static Item placeholder(Item item, String placeholderText) {
        item.placeholder = placeholderText;
        return item;
    }

    private static Item hide(Item item) {
        item.hidden = true;
        return item;
    }

    private static List<Group> buildGroups() {
        List<Group> groups = new ArrayList<>();

        // ---- 首页与公告 ----
        List<Item> site = new ArrayList<>();
        site.add(hint(textarea("home.welcome", "首页欢迎语", "欢迎来到校园社团管理平台"),
                "显示在学生端首页顶部，建议不超过 60 字。"));
        site.add(hint(text("notice.marquee", "公告跑马灯", "本学期社团招新进行中，欢迎同学们踊跃报名！"),
                "学生端首页横向滚动展示，留空则不显示。"));
        String[] carouselLabels = {"轮播图第 1 张", "轮播图第 2 张", "轮播图第 3 张"};
        for (int i = 0; i < carouselLabels.length; i++) {
            site.add(placeholder(text("carousel." + i, carouselLabels[i] + " · 图片地址", ""),
                    "https://… 或 /images/xxx.png"));
            site.add(placeholder(text("carousel." + i + ".link", carouselLabels[i] + " · 点击跳转地址", ""),
                    "可留空；填写后点击轮播图会跳转到该地址"));
        }
        groups.add(new Group("site", "首页与公告", "学生端首页看到的欢迎语、滚动公告与轮播图", site));

        // ---- 联系方式 ----
        List<Item> contact = new ArrayList<>();
        contact.add(hint(text("admin.contact", "管理员手机号", ""),
                "学生端「联系管理员成立社团」展示的电话。留空时自动取第一个平台管理员的手机号。"));
        contact.add(hint(text("admin.contactName", "管理员显示名称", "社团管理员"),
                "展示在手机号前面，例如「社团管理员 13800000000」。"));
        groups.add(new Group("contact", "联系方式", "学生在客户端联系管理员时看到的信息", contact));

        // ---- 业务开关 ----
        List<Item> business = new ArrayList<>();
        business.add(hint(toggle("join.apply.enabled", "允许学生提交入团申请", true),
                "关闭后学生端无法提交入团申请，只能由管理员在后台「社团成员」里添加。已提交的申请不受影响。"));
        groups.add(new Group("business", "业务开关", "影响客户端行为的开关，改完立即生效", business));

        // ---- 报表与考勤（cron 等交给页面上的「报表自动生成」图形化卡片，避免重复入口）----
        List<Item> report = new ArrayList<>();
        report.add(hide(hint(toggle("report.enabled", "启用定时生成考勤报表", true),
                "在页面「报表自动生成」卡片里用图形化方式设置。")));
        report.add(hide(text("report.periodType", "报表统计周期", "daily")));
        report.add(hide(text("report.cron", "报表生成时间（cron）", "0 0 2 * * *")));
        groups.add(new Group("report", "报表与考勤", "考勤报表自动生成的时间与周期", report));

        return List.copyOf(groups);
    }

    /* ===================== 查询 ===================== */

    /**
     * 全部分组（含隐藏项，隐藏项由前端过滤）
     *
     * @return 分组列表
     */
    public static List<Group> groups() {
        return GROUPS;
    }

    /**
     * 按 key 查配置项
     *
     * @param key 配置键
     * @return 配置项，未登记返回 null
     */
    public static Item find(String key) {
        if (key == null) {
            return null;
        }
        for (Group group : GROUPS) {
            for (Item item : group.getItems()) {
                if (item.getKey().equals(key)) {
                    return item;
                }
            }
        }
        return null;
    }

    /**
     * 目录内全部配置键（含隐藏项）
     *
     * @return 键集合
     */
    public static Set<String> keys() {
        Set<String> keys = new LinkedHashSet<>();
        for (Group group : GROUPS) {
            for (Item item : group.getItems()) {
                keys.add(item.getKey());
            }
        }
        return keys;
    }

    /**
     * 全部默认值
     *
     * @return key → 默认值
     */
    public static Map<String, String> defaults() {
        Map<String, String> defaults = new LinkedHashMap<>();
        for (Group group : GROUPS) {
            for (Item item : group.getItems()) {
                defaults.put(item.getKey(), item.getDefaultValue());
            }
        }
        return defaults;
    }

    /**
     * 按控件类型校验配置值（只校验目录内的键，未登记的键不限制）
     *
     * @param key   配置键
     * @param value 配置值（可为 null）
     * @return 中文错误说明，合法返回 null
     */
    public static String validate(String key, String value) {
        Item item = find(key);
        if (item == null) {
            return null;
        }
        String v = value == null ? "" : value.trim();
        if (item.isRequired() && v.isEmpty()) {
            return "「" + item.getLabel() + "」不能为空";
        }
        switch (item.getType()) {
            case TYPE_SWITCH -> {
                if (!"true".equals(v) && !"false".equals(v)) {
                    return "「" + item.getLabel() + "」只能是开启或关闭";
                }
            }
            case TYPE_NUMBER -> {
                if (v.isEmpty()) {
                    return null;
                }
                try {
                    int n = Integer.parseInt(v);
                    if (item.getMin() != null && n < item.getMin()) {
                        return "「" + item.getLabel() + "」不能小于 " + item.getMin();
                    }
                    if (item.getMax() != null && n > item.getMax()) {
                        return "「" + item.getLabel() + "」不能大于 " + item.getMax();
                    }
                } catch (NumberFormatException e) {
                    return "「" + item.getLabel() + "」要填整数";
                }
            }
            case TYPE_SELECT -> {
                boolean matched = item.getOptions().stream().anyMatch(o -> o.getValue().equals(v));
                if (!matched) {
                    return "「" + item.getLabel() + "」的取值不在可选范围内";
                }
            }
            case TYPE_TEXTAREA -> {
                if (v.length() > 2000) {
                    return "「" + item.getLabel() + "」太长了，请控制在 2000 字以内";
                }
            }
            default -> {
                if (v.length() > 500) {
                    return "「" + item.getLabel() + "」太长了，请控制在 500 字以内";
                }
            }
        }
        return null;
    }
}
