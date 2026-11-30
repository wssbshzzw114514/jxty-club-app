package fun.wsss.web.report.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 考勤报表快照
 *
 * <p>同社团同周期重复生成时先删旧快照再写入。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Data
@TableName("attendance_report")
public class AttendanceReport {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long teamId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date periodStart;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date periodEnd;

    /**
     * 周期类型: daily/weekly/monthly/custom
     */
    private String periodType;

    /**
     * 汇总 JSON（场次数、总人数等）
     */
    private String summaryJson;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
