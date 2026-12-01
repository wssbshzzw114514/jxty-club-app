package fun.wsss.web.user.entity;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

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
    /** 是否超级管理员（v1.2）：1-超管；其余为 0 */
    private Integer isSuper;
    /** 模块权限集合（v1.2）：超管返回 ["*"]，普通管理员为分配到的 key 列表 */
    private List<String> permissions;
}
