package fun.wsss.web.quitapply.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 退出社团申请列表 VO（含社团名与申请人姓名）
 *
 * @author backend-dev（jxty-club-app v1.3）
 */
@Data
public class QuitApplyVo {
    private Long id;
    private Long memberId;
    private Long teamId;
    private String teamName;
    private Long userId;
    private String realName;
    private String reason;
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date applyTime;
    private Long reviewerId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date reviewTime;
}
