package fun.wsss.web.quitapply.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 申请退出社团（v1.3）
 *
 * <p>status: 0-待审 1-通过 2-驳回。通过后把对应 member.status 置 0（逻辑退出）。
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Data
@TableName("quit_apply")
public class QuitApply {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long memberId;

    private Long teamId;

    private Long userId;

    private String reason;

    /** 0-待审 1-通过 2-驳回 */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date applyTime;

    private Long reviewerId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date reviewTime;
}
