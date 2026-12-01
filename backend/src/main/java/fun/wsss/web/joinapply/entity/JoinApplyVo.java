package fun.wsss.web.joinapply.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 加入社团申请列表 VO（含社团名，不含任何身份证明文/哈希）
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Data
public class JoinApplyVo {
    private Long id;
    private Long teamId;
    private String teamName;
    private Long userId;
    private String className;
    private String realName;
    private String phone;
    private String idCardMask;
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date applyTime;
    private Long reviewerId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date reviewTime;
    private String reviewComment;
}
