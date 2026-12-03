package fun.wsss.web.teamapply.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 社团申请（后台列表，带申请人/分类名称）
 *
 * @author Wsssfun
 */
@Data
public class TeamApplyVo {
    private Long id;
    private String name;
    private String categoryName;
    private String reason;
    private String applicantName;
    private String phone;
    private String applicantClass;
    private Long applicantId;
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm", timezone = "GMT+8")
    private Date createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm", timezone = "GMT+8")
    private Date reviewTime;
    private String rejectReason;
    private Long teamId;
}
