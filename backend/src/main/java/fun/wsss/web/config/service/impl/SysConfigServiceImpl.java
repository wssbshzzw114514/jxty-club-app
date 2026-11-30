package fun.wsss.web.config.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import fun.wsss.web.config.entity.SysConfig;
import fun.wsss.web.config.mapper.SysConfigMapper;
import fun.wsss.web.config.service.SysConfigService;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.Map;

/**
 * 系统配置服务实现
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Service
public class SysConfigServiceImpl extends ServiceImpl<SysConfigMapper, SysConfig>
        implements SysConfigService {

    @Override
    public String getValue(String key, String defaultValue) {
        SysConfig config = getById(key);
        return config == null || config.getCfgValue() == null ? defaultValue : config.getCfgValue();
    }

    @Override
    public int putValues(Map<String, String> configs) {
        int count = 0;
        if (configs == null) {
            return 0;
        }
        for (Map.Entry<String, String> entry : configs.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                continue;
            }
            SysConfig config = new SysConfig();
            config.setCfgKey(entry.getKey().trim());
            config.setCfgValue(entry.getValue());
            config.setUpdateTime(new Date());
            // H2/MySQL 均支持 upsert 语义：先删后插最简单且方言中立
            removeById(config.getCfgKey());
            if (save(config)) {
                count++;
            }
        }
        return count;
    }
}
