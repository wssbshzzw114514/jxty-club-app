package fun.wsss.web.home.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import fun.wsss.web.config.entity.SysConfig;
import fun.wsss.web.config.service.SysConfigService;
import fun.wsss.web.news.entity.News;
import fun.wsss.web.news.service.NewsService;
import fun.wsss.web.team.entity.Team;
import fun.wsss.web.team.service.TeamService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学生首页聚合控制器
 *
 * <p>轮播图（sys_config carousel.*）、公告跑马灯（notice.marquee）、欢迎语（home.welcome）、
 * 推荐社团（基座 team has_top）、最新活动（基座 news type=0 已发布）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@RestController
@RequestMapping("/api/home")
public class HomeController {

    private final SysConfigService sysConfigService;
    private final TeamService teamService;
    private final NewsService newsService;

    public HomeController(SysConfigService sysConfigService,
                          TeamService teamService,
                          NewsService newsService) {
        this.sysConfigService = sysConfigService;
        this.teamService = teamService;
        this.newsService = newsService;
    }

    /**
     * 首页聚合数据（需登录）
     *
     * @return 轮播图/公告/欢迎语/推荐社团/最新活动
     */
    @GetMapping("/bootstrap")
    public ResultVo bootstrap() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("carousel", loadCarousel());
        data.put("notice", Map.of("marquee", sysConfigService.getValue("notice.marquee", "")));
        data.put("welcome", sysConfigService.getValue("home.welcome", "欢迎回来"));
        data.put("recommendTeams", loadRecommendTeams());
        data.put("newActivities", loadNewActivities());
        return ResultUtils.success("查询成功", data);
    }

    /**
     * 轮播图：sys_config 中 carousel.* 配置，值为 JSON 数组 [{image,link}]；
     * 若未配置则返回空列表
     */
    private List<Map<String, Object>> loadCarousel() {
        String json = sysConfigService.getValue("carousel", "");
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            return mapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<>() {
            });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private List<Team> loadRecommendTeams() {
        QueryWrapper<Team> query = new QueryWrapper<>();
        query.lambda().eq(Team::getHasTop, "1").orderByAsc(Team::getCreateTime);
        return teamService.list(query);
    }

    private List<News> loadNewActivities() {
        QueryWrapper<News> query = new QueryWrapper<>();
        query.lambda()
                .eq(News::getType, "0")
                .eq(News::getStatus, 1)
                .orderByDesc(News::getCreateTime)
                .last("limit 8");
        return newsService.list(query);
    }
}
