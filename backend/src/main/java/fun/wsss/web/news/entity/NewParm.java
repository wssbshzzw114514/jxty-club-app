package fun.wsss.web.news.entity;


import lombok.Data;

/**
 * @author Wsssfun
 * @date 2024/11/19 01:47
 */
@Data
public class NewParm {
    private Integer currentPage = 1;
    private Integer pageSize = 10;
    private String title;
    private String type;
    /** 仅管理员可用：0-草稿 1-已发布 */
    private Integer status;
    /** 统一关键字模糊搜索（v1.8）：标题 / 正文 / 地点 任一命中 */
    private String keyword;
}
