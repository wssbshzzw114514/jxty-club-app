package fun.wsss.web.roster.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 学生花名册实体
 *
 * <p>身份证号只存 SHA-256 哈希（id_card_hash），库里与日志都不出现明文。
 *
 * @author backend-dev（jxty-club-app 阶段2）
 */
@Data
@TableName("student_roster")
public class StudentRoster {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 学年学期，如 2026-2027-1
     */
    private String semester;

    /**
     * 班级名称
     */
    private String className;

    /**
     * 真实姓名
     */
    private String realName;

    /**
     * 身份证号 SHA-256 哈希（hex），严禁输出明文
     */
    private String idCardHash;

    /**
     * 手机号（身份识别与联系，同学期唯一）
     */
    private String phone;

    /**
     * 状态: 1-正常 0-停用（停用后无法核验登录）
     */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
