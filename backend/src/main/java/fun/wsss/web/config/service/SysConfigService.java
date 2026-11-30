package fun.wsss.web.config.service;

import com.baomidou.mybatisplus.extension.service.IService;
import fun.wsss.web.config.entity.SysConfig;

/**
 * 系统配置服务
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
public interface SysConfigService extends IService<SysConfig> {

    /**
     * 读取配置值（不存在返回默认值）
     *
     * @param key          配置键
     * @param defaultValue 默认值
     * @return 配置值
     */
    String getValue(String key, String defaultValue);

    /**
     * 批量写入配置（upsert）
     *
     * @param configs 键值对
     * @return 写入条数
     */
    int putValues(java.util.Map<String, String> configs);
}
