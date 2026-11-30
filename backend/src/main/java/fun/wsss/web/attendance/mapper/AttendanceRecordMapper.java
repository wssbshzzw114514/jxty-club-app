package fun.wsss.web.attendance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import fun.wsss.web.attendance.entity.AttendanceRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 签到记录Mapper
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Mapper
public interface AttendanceRecordMapper extends BaseMapper<AttendanceRecord> {
}
