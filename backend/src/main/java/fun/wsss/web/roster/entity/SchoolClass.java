package fun.wsss.web.roster.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 班级名单（学校统一维护，管理员只能从这里选班级，不能手输）
 *
 * <p>一个年级（如「23级」）下若干班级，班级名是全称（如「23化工工艺2班」）。
 * 花名册的 semester 字段自 v1.10 起存年级标签，与这里的 grade 对齐。
 *
 * @author backend-dev（jxty-club-app v1.10）
 */
@Data
@TableName("school_class")
public class SchoolClass {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 年级标签，如 23级 / 24级 / 25级 */
    private String grade;

    /** 班级全称，如 23化工工艺2班 */
    private String name;

    /** 排序号（仅展示用） */
    private Integer sort;

    /** 1-启用 0-停用 */
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    /** 该班在册学生数（仅展示，不落库） */
    @TableField(exist = false)
    private Long studentCount;
}
