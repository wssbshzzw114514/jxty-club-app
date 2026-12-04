package fun.wsss.web.team.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 社团成员（管理端使用，带成员记录ID与身份信息）
 *
 * @author backend-dev（jxty-club-app v1.6）
 */
@Data
public class TeamMemberRow {
    /** member 表主键，管理端改角色/移除时用 */
    private Long memberId;
    private Long userId;
    private String userName;
    /** 登录账号（学生为 stu_{花名册ID}） */
    private String account;
    /** 0-普通成员 1-管理员 2-社长 3-指导教师 */
    private Integer role;
    /** 0-已退出 1-正常 */
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private Date joinTime;
    private String phone;
    private String className;
    /** 所属社团名称（考勤、社长板块跨社团展示用） */
    private String teamName;
}
