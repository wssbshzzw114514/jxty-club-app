package fun.wsss.web.attendance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import fun.wsss.web.attendance.entity.AttendanceSession;
import org.apache.ibatis.annotations.Mapper;

/**
 * 考勤场次Mapper
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Mapper
public interface AttendanceSessionMapper extends BaseMapper<AttendanceSession> {
}
