package fun.wsss.web.team.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import fun.wsss.config.jackson.LenientDateDeserializer;
import lombok.Data;

import java.util.Date;

/**
 * 社团实体类
 *
 * <p>createTime 输出固定 {@code yyyy-MM-dd}（客户端按此解析），
 * 入参则用宽松反序列化，兼容 WebUI 传来的 {@code yyyy-MM-dd HH:mm:ss}，
 * 避免编辑社团时因日期格式不一致直接 500。
 *
 * @author Wsssfun
 * @date 2024/11/1 21:18
 */
@Data
@TableName("team")
public class Team {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long categoryId;
    private String name;
    private String image;
    private String details;
    @JsonFormat(pattern = "yyyy-MM-dd")
    @JsonDeserialize(using = LenientDateDeserializer.class)
    private Date createTime;
    private String hasTop;

    /**
     * 负责人（社长姓名，展示用；v1.6）
     */
    private String leader;

    /**
     * 活动地点（v1.6）
     */
    private String location;

    /**
     * 成立时间（v1.6）
     */
    @JsonFormat(pattern = "yyyy-MM-dd")
    @JsonDeserialize(using = LenientDateDeserializer.class)
    private Date foundDate;

    /**
     * 学生社长（v1.11.1，按 member.role=2 实时反查，不落库）
     *
     * <p>多人时以「、」拼接；没有时前端显示「无」。
     */
    @TableField(exist = false)
    private String studentLeader;

    /**
     * 指导老师（v1.11.1，按 member.role=3 实时反查，不落库）
     */
    @TableField(exist = false)
    private String advisor;
}
