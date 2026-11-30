package fun.wsss.web.user.entity;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 登录响应数据
 *
 * @author Wsssfun
 */
@Data
@AllArgsConstructor
public class LoginVO {
    private String token;
    private Long userId;
    private String username;
    private String nickname;
    private Integer isAdmin;
    /** 用户类型: 0-学生 1-教师 2-管理员（本项目新增，教师/学生登录均返回） */
    private Integer userKind;
}
