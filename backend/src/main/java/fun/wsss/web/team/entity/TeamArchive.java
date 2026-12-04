package fun.wsss.web.team.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 已删除社团归档（v1.8 新增）
 *
 * <p>删除社团时把社团本体 + 成员 / 考勤场次 / 签到记录 / 请假 / 报表快照
 * 打包进 {@code snapshotJson} 存起来，管理员可从「已删除社团」列表原样恢复。
 * 恢复时用新的自增 ID 重建社团，历史数据的 team_id 一并改写。
 *
 * @author backend-dev（v1.8）
 */
@Data
@TableName("team_archive")
public class TeamArchive {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 原社团 ID（恢复后一般是新 ID） */
    private Long teamId;

    private String teamName;

    private Long categoryId;

    private String image;

    private String details;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    private String hasTop;

    private String leader;

    private String location;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date foundDate;

    /** 依赖数据快照（JSON）：members / sessions / records / leaves / reports / reportItems */
    private String snapshotJson;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date deletedAt;

    /** 执行删除的管理员 user_id */
    private Long deletedBy;

    private String deletedByName;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date restoredAt;

    /** 0-已删除待找回 1-已恢复 */
    private Integer status;
}
