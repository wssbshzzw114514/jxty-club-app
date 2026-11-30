package fun.wsss.web.report.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import fun.wsss.web.report.entity.AttendanceReportItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 考勤报表快照明细Mapper
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Mapper
public interface AttendanceReportItemMapper extends BaseMapper<AttendanceReportItem> {
}
