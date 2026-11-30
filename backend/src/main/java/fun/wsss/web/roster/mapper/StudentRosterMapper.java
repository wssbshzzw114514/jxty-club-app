package fun.wsss.web.roster.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import fun.wsss.web.roster.entity.StudentRoster;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学生花名册Mapper
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Mapper
public interface StudentRosterMapper extends BaseMapper<StudentRoster> {
}
