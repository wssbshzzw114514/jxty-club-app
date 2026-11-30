package fun.wsss.web.config.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import fun.wsss.web.config.entity.SysConfig;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统配置Mapper
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Mapper
public interface SysConfigMapper extends BaseMapper<SysConfig> {
}
