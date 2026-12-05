package fun.wsss.web.user.entity;

import lombok.Data;

/**
 * 登录请求参数
 *
 * @author Wsssfun
 */
@Data
public class LoginDTO {
    private String username;
    private String password;
    /**
     * 期望的账号类型（v1.10.2）：0-学生 1-教师 2-管理员，空表示不限制。
     * 教师与管理员允许同名，WebUI 登录传 2，客户端教师登录不传（优先非管理员账号）。
     */
    private Integer kind;
}
