package fun.wsss.web.config;

import fun.wsss.web.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * 软件自定义：配置读写、报表周期配置、学生首页聚合。
 */
class ConfigHomeTest extends AbstractIntegrationTest {

    @Test
    void configCrudRequiresAdmin() throws Exception {
        // 非管理员不能读写
        mockMvc.perform(get("/api/config").header("token", token(50L, 0)))
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(put("/api/config")
                        .header("token", token(50L, 0))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"home.welcome\":\"x\"}}"))
                .andExpect(jsonPath("$.code").value(403));

        // 管理员批量写入
        mockMvc.perform(put("/api/config")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"home.welcome\":\"同学们好\",\"notice.marquee\":\"周五社团招新\"}}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/config").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[?(@.cfgKey=='home.welcome')].cfgValue").value("同学们好"));

        // 覆盖更新
        mockMvc.perform(put("/api/config")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{\"home.welcome\":\"新欢迎语\"}}"))
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/api/config").header("token", adminToken()))
                .andExpect(jsonPath("$.data[?(@.cfgKey=='home.welcome')].cfgValue").value("新欢迎语"));
    }

    @Test
    void reportScheduleConfig() throws Exception {
        mockMvc.perform(get("/api/config/report-schedule").header("token", adminToken()))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.cron").value("0 0 2 * * *"))
                .andExpect(jsonPath("$.data.periodType").value("daily"))
                .andExpect(jsonPath("$.data.enabled").value(true));

        mockMvc.perform(put("/api/config/report-schedule")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cron\":\"0 0 3 * * *\",\"periodType\":\"weekly\",\"enabled\":false}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/config/report-schedule").header("token", adminToken()))
                .andExpect(jsonPath("$.data.cron").value("0 0 3 * * *"))
                .andExpect(jsonPath("$.data.periodType").value("weekly"))
                .andExpect(jsonPath("$.data.enabled").value(false));

        // 非法 cron / periodType 被拒绝（v1.9 起统一返回 400 + 中文说明，不再暴露技术细节）
        mockMvc.perform(put("/api/config/report-schedule")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cron\":\"not-a-cron\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("生成时间设置有误，请重新选择频率与时间"));
        mockMvc.perform(put("/api/config/report-schedule")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodType\":\"hourly\"}"))
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("统计周期只能是每天、每周或每月"));
    }

    @Test
    void homeBootstrapAggregates() throws Exception {
        mockMvc.perform(put("/api/config")
                        .header("token", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configs\":{"
                                + "\"carousel\":\"[{\\\"image\\\":\\\"/images/a.png\\\",\\\"link\\\":\\\"\\\"}]\","
                                + "\"notice.marquee\":\"周一升旗\","
                                + "\"home.welcome\":\"欢迎回家\"}}"))
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/api/home/bootstrap").header("token", token(51L, 0)))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.welcome").value("欢迎回家"))
                .andExpect(jsonPath("$.data.notice.marquee").value("周一升旗"))
                .andExpect(jsonPath("$.data.carousel[0].image").value("/images/a.png"))
                .andExpect(jsonPath("$.data.recommendTeams").isArray())
                .andExpect(jsonPath("$.data.newActivities").isArray());

        // 未登录不可访问
        mockMvc.perform(get("/api/home/bootstrap"))
                .andExpect(jsonPath("$.code").value(401));
    }
}
