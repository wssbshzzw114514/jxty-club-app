package fun.wsss.web.roster.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.util.Date;

/**
 * 学生花名册实体
 *
 * <p>身份证号只存 SHA-256 哈希（id_card_hash），库里与日志都不出现明文；
 * 另存前 3 后 4 脱敏串 {@code id_card_mask} 供学生详情展示当前证件号，
 * 对外暴露 {@code hasIdCard} 与 {@code idCardMask}，编辑时提供新身份证号才会重新计算哈希。
 *
 * @author backend-dev（jxty-club-app 阶段2 / v1.6 增加性别与更新时间）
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
     * 学号 / 学籍号（v1.9 起，可空）
     *
     * <p>各类花名册里最可靠的唯一标识：导入时优先按「学期 + 学号」判重与更新，
     * 为空时自动回落到手机号、再回落到班级 + 姓名。
     */
    private String studentNo;

    /**
     * 真实姓名
     */
    private String realName;

    /**
     * 性别：男 / 女（可为空）
     */
    private String gender;

    /**
     * 身份证号 SHA-256 哈希（hex），严禁输出明文
     */
    @JsonIgnore
    private String idCardHash;

    /**
     * 手机号（身份识别与联系，同学期唯一；真实名单可能缺失，允许为空）
     */
    private String phone;

    /**
     * 状态: 1-正常 0-停用（停用后无法核验登录）
     */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;

    /**
     * 身份证脱敏展示串（前 3 后 4，如 360***********1234），仅用于学生详情展示当前证件号。
     * 明文绝不落库；未录入身份证时为 null。
     */
    private String idCardMask;

    /**
     * 是否已录入真实身份证号（仅用于展示，不落库）
     */
    @TableField(exist = false)
    private Boolean hasIdCard;

    /**
     * 身份证号后四位（脱敏展示，仅内存计算，不落库）
     */
    @TableField(exist = false)
    private String idCardTail;

    /**
     * 所属社团展示串，如「吉他社(社长)、篮球社」（仅用于列表展示，不落库）
     */
    @TableField(exist = false)
    private String teamNames;
}
