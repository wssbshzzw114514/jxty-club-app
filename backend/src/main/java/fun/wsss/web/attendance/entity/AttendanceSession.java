package fun.wsss.web.attendance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 考勤场次实体
 *
 * <p>code 为 6 位随机签到码；qr_token 为 HMAC-SHA256(sessionId|expireEpoch, key=JWT_SECRET) 的 hex，
 * 二维码内容 = attend://{qrToken}。status: 1-进行中 0-已结束。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Data
@TableName("attendance_session")
public class AttendanceSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long teamId;

    private String title;

    private Long creatorId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date startTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date endTime;

    /**
     * 允许迟到分钟数：checkin_time > start_time + late_minutes 记迟到（status=2）
     */
    private Integer lateMinutes;

    /**
     * 6 位随机签到码
     */
    private String code;

    /**
     * 二维码 token（HMAC hex）
     */
    private String qrToken;

    /**
     * 状态: 1-进行中 0-已结束
     */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
