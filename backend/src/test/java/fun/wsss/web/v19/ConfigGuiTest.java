package fun.wsss.web.v19;

import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * v1.9 需求 6 / 7：系统配置与报表周期必须是「看得懂、点得到」的图形化设置。
 *
 * <p>锁定的行为：
 * <ol>
 *   <li>{@code GET /api/config/schema} 返回中文分组与控件类型，库里的配置项都能翻译成图形控件；</li>
 *   <li>报表时间不再以 cron 暴露，保存时只收发「频率 + 周几/几号 + 时 + 分」；</li>
 *   <li>非法值返回中文提示，不出现英文异常与堆栈；</li>
 *   <li>「立即生成一次」可用，作为补报表入口。</li>
 * </ol>
 */
class ConfigGuiTest extends AbstractIntegrationTest {

    private static final String SCHEMA = "/api/config/schema";
    private static final String SCHEDULE = "/api/config/report-schedule";

    @Test
    void schemaReturnsChineseGroupsAndControlTypes() throws Exception {
        mockMvc.perform(get(SCHEMA).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                // 分组用中文名，用户不需要认识配置键
                .andExpect(jsonPath("$.data.groups[*].name",
                        hasItems("首页与公告", "业务开关")))
                // v1.10：不再有「联系方式」整块，学生不直接联系超级管理员
                .andExpect(jsonPath("$.data.groups[*].name", not(hasItem("联系方式"))))
                .andExpect(jsonPath("$.data.groups[*].items[*].key", not(hasItem("admin.contact"))))
                .andExpect(jsonPath("$.data.groups[*].items[*].key", not(hasItem("admin.contactName"))))
                // 每个配置项都能翻译成具体控件
                .andExpect(jsonPath("$.data.groups[*].items[*].key",
                        hasItems("home.welcome", "notice.marquee", "join.apply.enabled")))
                .andExpect(jsonPath("$.data.groups[*].items[*].type",
                        hasItems("textarea", "switch", "text")))
                // 报表 cron 不进图形化表单（由「报表自动生成」卡片单独维护），避免两个入口打架
                .andExpect(jsonPath("$.data.groups[*].items[*].key", not(hasItem("report.cron"))));
    }

    @Test
    void saveConfigValidatesAndPersists() throws Exception {
        // 合法值 → 落库
        mockMvc.perform(put("/api/config").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"join.apply.enabled\":\"false\","
                                + "\"notice.marquee\":\"社团文化节报名中\"}}"))
                .andExpect(jsonPath("$.code").value(200));

        // 读回（走老接口，直接看落库结果）
        mockMvc.perform(get("/api/config").header("token", adminToken()))
                .andExpect(jsonPath("$.data[?(@.cfgKey=='join.apply.enabled')].cfgValue", hasItem("false")))
                .andExpect(jsonPath("$.data[?(@.cfgKey=='notice.marquee')].cfgValue", hasItem("社团文化节报名中")));

        // 非法开关值 → 中文提示 + 400（不是英文异常）
        mockMvc.perform(put("/api/config").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"join.apply.enabled\":\"maybe\"}}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("「允许学生提交入团申请」只能是开启或关闭"));
    }

    @Test
    void closedJoinApplyBlocksStudentSubmitWithChineseMessage() throws Exception {
        mockMvc.perform(put("/api/config").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"join.apply.enabled\":\"false\"}}"))
                .andExpect(jsonPath("$.code").value(200));

        // 关闭开关后学生提交入团申请必须被中文拒绝（参数校验之前就拦下）
        mockMvc.perform(post("/api/join-apply").header("token", token(999999L, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("当前未开放自主申请入团，请联系社团管理员"));
    }

    @Test
    void reportScheduleUsesFrequencyInsteadOfCron() throws Exception {
        mockMvc.perform(put(SCHEDULE).header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"frequency\":\"weekly\",\"dayOfWeek\":3,"
                                + "\"dayOfMonth\":1,\"hour\":7,\"minute\":30}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get(SCHEDULE).header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.frequency").value("weekly"))
                .andExpect(jsonPath("$.data.dayOfWeek").value(3))
                .andExpect(jsonPath("$.data.hour").value(7))
                .andExpect(jsonPath("$.data.minute").value(30))
                .andExpect(jsonPath("$.data.periodType").value("weekly"))
                .andExpect(jsonPath("$.data.simple").value(true))
                // 屏幕上给人看的是这句话，而不是 cron 表达式
                .andExpect(jsonPath("$.data.description").value("每周三 07:30"))
                .andExpect(jsonPath("$.data.periodText").value("上周一至上周日"))
                .andExpect(jsonPath("$.data.cron").value("0 30 7 * * WED"))
                .andExpect(jsonPath("$.data.nextRuns").isArray());
    }

    @Test
    void reportScheduleRejectsBadTimeWithChineseMessage() throws Exception {
        mockMvc.perform(put(SCHEDULE).header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"frequency\":\"daily\",\"hour\":25,\"minute\":0}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("生成时间「时」要填 0 到 23 之间的整数"));

        mockMvc.perform(put(SCHEDULE).header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"frequency\":\"monthly\",\"dayOfMonth\":31,\"hour\":2,\"minute\":0}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("每月生成请选择 1 到 28 号（避免月末缺号）"));
    }

    @Test
    void runReportNowGeneratesForLastPeriod() throws Exception {
        mockMvc.perform(put(SCHEDULE).header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"frequency\":\"daily\",\"hour\":2,\"minute\":0}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post(SCHEDULE + "/run-now").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.periodText").value("前一天"))
                .andExpect(jsonPath("$.data.generated").isNumber());
    }

    @Test
    void resetRestoresDefaultsForSelectedKeys() throws Exception {
        mockMvc.perform(put("/api/config").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"notice.marquee\":\"临时公告\"}}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/api/config/reset").header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keys\":[\"notice.marquee\"]}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/config").header("token", adminToken()))
                .andExpect(jsonPath("$.data[?(@.cfgKey=='notice.marquee')].cfgValue",
                        hasItem("本学期社团招新进行中，欢迎同学们踊跃报名！")));
    }
}
