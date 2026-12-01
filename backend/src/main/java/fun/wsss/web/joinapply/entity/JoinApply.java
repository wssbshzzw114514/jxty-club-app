package fun.wsss.web.joinapply.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 申请加入社团（v1.3）
 *
 * <p>status: 0-待审 1-通过 2-驳回。
 * 身份证号只存 SHA-256 哈希（id_card_hash）与脱敏串（id_card_mask，前 3 后 4），
 * 任何接口/日志/导出不得出现完整身份证号。
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Data
@TableName("join_apply")
public class JoinApply {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long teamId;

    private Long userId;

    /** 班级 */
    private String className;

    /** 姓名 */
    private String realName;

    /** 联系方式（手机号） */
    private String phone;

    /** 身份证号 SHA-256 哈希（hex） */
    private String idCardHash;

    /** 身份证号脱敏串（前 3 后 4），仅用于展示 */
    private String idCardMask;

    /** 0-待审 1-通过 2-驳回 */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date applyTime;

    private Long reviewerId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date reviewTime;

    private String reviewComment;
}
