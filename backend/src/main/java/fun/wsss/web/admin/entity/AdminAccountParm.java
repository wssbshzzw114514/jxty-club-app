package fun.wsss.web.admin.entity;

import lombok.Data;

import java.util.List;

/**
 * 管理员账号新建/编辑入参（v1.2）
 *
 * @author backend-dev（jxty-club-app 阶段3）
 */
@Data
public class AdminAccountParm {

    /** 登录名（仅新建时使用，编辑不允许改） */
    private String username;

    /** 密码（仅新建/重置时使用） */
    private String password;

    /**
     * 姓名（v1.13 起可省略：管理员的用户名即姓名，未填时自动取用户名）
     */
    private String realName;

    /** 手机号 */
    private String phone;

    /** 权限 key 列表 */
    private List<String> permissions;

    /** 状态：1-启用 0-禁用 */
    private Integer status;
}
