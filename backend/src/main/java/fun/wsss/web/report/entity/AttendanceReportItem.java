package fun.wsss.web.report.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 考勤报表快照明细（每成员一行）
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Data
@TableName("attendance_report_item")
public class AttendanceReportItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reportId;

    private Long userId;

    private String nickName;

    /**
     * 班级（v1.3 身份识别）：由 sys_user.username=stu_{rosterId} 反查花名册，解析不到为 null
     */
    private String className;

    /**
     * 手机号（v1.3 身份识别）：反查花名册，回落 user.phone
     */
    private String phone;

    /**
     * 周期内应到场次数（加入期间 status=1 的场次数）
     */
    private Integer shouldAttend;

    private Integer attended;

    private Integer absent;

    private Integer late;

    private Integer leave;

    /**
     * 出勤率（百分比，保留 1 位小数，如 85.5）
     */
    private Double rate;
}
