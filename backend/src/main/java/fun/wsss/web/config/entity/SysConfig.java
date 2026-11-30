package fun.wsss.web.config.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 系统配置实体
 *
 * <p>carousel.*、notice.marquee、home.welcome、report.* 等键值对（cfg_key 主键）。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Data
@TableName("sys_config")
public class SysConfig {

    @TableId(value = "cfg_key")
    private String cfgKey;

    private String cfgValue;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;
}
