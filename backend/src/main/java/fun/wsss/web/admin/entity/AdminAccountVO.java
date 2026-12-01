package fun.wsss.web.admin.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;
import java.util.List;

/**
 * 管理员账号列表项（v1.2）
 *
 * <p>不包含 password；权限以数组下发，前端无需再拆分逗号串。
 *
 * @author backend-dev（jxty-club-app 阶段3）
 */
@Data
public class AdminAccountVO {

    /** 用户ID */
    private Long id;

    /** 登录名 */
    private String username;

    /** 姓名（落在 sys_user.nick_name） */
    private String realName;

    /** 手机号 */
    private String phone;

    /** 是否超级管理员：1-超管 0-普通管理员 */
    private Integer isSuper;

    /** 状态：1-启用 0-禁用 */
    private Integer status;

    /** 权限 key 列表（超管返回 ["*"]） */
    private List<String> permissions;

    /** 建号时间（与项目其它接口一致：yyyy-MM-dd HH:mm:ss / GMT+8） */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
