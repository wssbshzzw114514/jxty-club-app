package fun.wsss.web.user.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 登录响应数据
 *
 * @author Wsssfun
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginVO {
    private String token;
    private Long userId;
    private String username;
    private String nickname;
    private Integer isAdmin;
    /** 用户类型: 0-学生 1-教师 2-管理员（本项目新增，教师/学生登录均返回） */
    private Integer userKind;
    /** 是否超级管理员（v1.2）：1-超管；其余为 0 */
    private Integer isSuper;
    /** 模块权限集合（v1.2）：超管返回 ["*"]，普通管理员为分配到的 key 列表 */
    private List<String> permissions;
    /** v1.8：1-首次登录需强制改密（后台统一建号的学生/教师），0-正常 */
    private Integer mustChangePassword;
    /** v1.8：1-学生账号已完成手机号密码绑定 */
    private Integer bindStatus;

    public LoginVO(String token, Long userId, String username, String nickname,
                   Integer isAdmin, Integer userKind, Integer isSuper, List<String> permissions) {
        this(token, userId, username, nickname, isAdmin, userKind, isSuper, permissions, 0, 0);
    }
}
