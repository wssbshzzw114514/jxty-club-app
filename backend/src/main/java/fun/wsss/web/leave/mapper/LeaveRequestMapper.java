package fun.wsss.web.leave.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import fun.wsss.web.leave.entity.LeaveRequest;
import org.apache.ibatis.annotations.Mapper;

/**
 * 请假申请Mapper
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Mapper
public interface LeaveRequestMapper extends BaseMapper<LeaveRequest> {
}
