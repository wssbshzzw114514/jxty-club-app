package fun.wsss.web.signup.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 报名视图对象（关联活动与用户信息）
 *
 * @author Wsssfun
 */
@Data
public class SignupVo {
    private Long id;
    private Long newsId;
    private Long userId;
    private Integer status;

    /** 活动标题 */
    private String title;
    /** 活动封面 */
    private String image;
    /** 活动时间（news.create_time） */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date activityTime;
    /** 报名时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm", timezone = "GMT+8")
    private Date signupTime;

    /** 报名用户（管理员查看名单时用） */
    private String userName;
    private String phone;

    /** 0-未签到 1-已签到 */
    private Integer checkedIn;
    /** 签到时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm", timezone = "GMT+8")
    private Date checkinTime;
}
