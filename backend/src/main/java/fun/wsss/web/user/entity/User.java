package fun.wsss.web.user.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.util.Date;

/**
 * 用户实体类
 *
 * @author Wsssfun
 * @date 2024/10/22 23:55
 */
@Data
@TableName("sys_user")
public class User {

    /**
     * 主键ID
     */
    @TableId(value = "user_id")
    private Long userId;

    /**
     * 用户名
     */
    @TableField("username")
    private String username;

    /**
     * 密码
     */
    @TableField("password")
    private String password;

    /**
     * 昵称
     */
    @TableField("nick_name")
    private String nickname;

    /**
     * 性别
     */
    @TableField("sex")
    private String sex;

    /**
     * 手机号
     */
    @TableField("phone")
    private String phone;

    /**
     * 状态
     */
    @TableField("status")
    private Integer status;

    /**
     * 是否为管理员
     */
    @TableField("is_admin")
    private Integer isAdmin;

    /**
     * 头像相对路径
     */
    @TableField("avatar")
    private String avatar;

    /**
     * 密保问题
     */
    @TableField("security_question")
    private String securityQuestion;

    /**
     * 密保答案（BCrypt），只用于校验，不返回给前端
     */
    @TableField("security_answer_hash")
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String securityAnswerHash;

    /**
     * 用户类型: 0-学生 1-教师 2-管理员（本项目新增，见 migration-v1.sql）
     */
    @TableField("user_kind")
    private Integer userKind;

    /**
     * 是否超级管理员（v1.2 新增，见 migration-v2.sql）：1-超管，不受权限集合限制
     */
    @TableField("is_super")
    private Integer isSuper;

    /**
     * 模块权限集合（v1.2 新增），逗号分隔的权限 key，如 {@code roster,roster.import,teacher}；
     * 超级管理员可为 {@code *}。普通管理员按此集合判定模块级权限。
     */
    @TableField("permissions")
    private String permissions;

    /**
     * 建号时间（v1.2 新增，仅管理端列表展示用；存量行为 null）
     */
    @TableField("create_time")
    private Date createTime;
}
