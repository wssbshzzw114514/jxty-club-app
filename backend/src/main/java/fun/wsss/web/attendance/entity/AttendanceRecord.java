package fun.wsss.web.attendance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 签到记录实体
 *
 * <p>status: 1-出勤 2-迟到；method: code/qr/manual。
 * (session_id, user_id) 唯一约束保证一人一签。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Data
@TableName("attendance_record")
public class AttendanceRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sessionId;

    private Long userId;

    /**
     * 状态: 1-出勤 2-迟到
     */
    private Integer status;

    /**
     * 签到方式: code-签到码 qr-二维码 manual-手动点名/补签
     */
    private String method;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date checkinTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
