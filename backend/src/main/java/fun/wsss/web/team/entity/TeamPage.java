package fun.wsss.web.team.entity;


import lombok.Data;

/**
 * 社团分页
 *
 * @author Wsssfun
 * @date 2024/11/1 21:23
 */
@Data
public class TeamPage {
    private Integer currentPage = 1;
    private Integer pageSize = 10;
    private String name;
    /** 统一关键字模糊搜索（v1.8）：名称 / 负责人 / 地点 任一命中 */
    private String keyword;
}
