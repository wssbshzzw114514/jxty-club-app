package fun.wsss.web.roster.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.util.Date;

/**
 * 毕业学生归档（v1.11.1）
 *
 * <p>从花名册清除毕业后，学生信息并不丢：这里保留整行花名册快照、原来的社团身份、
 * 清除时间与操作人。归档页可以从这里随时查回，也可以「恢复到花名册」。
 *
 * <p>身份证号仍只存哈希，且对外隐藏（{@code @JsonIgnore}），与花名册安全口径一致。
 */
@Data
@TableName("graduated_archive")
public class GraduatedArchive {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 原花名册ID（唯一，归档后花名册行已删除） */
    private Long rosterId;

    /** v2.1.3 P1-03：归档时原学生账号ID，恢复时用于重连 attendance_record */
    private Long oldUserId;

    private String semester;
    private String className;
    private String studentNo;
    private String realName;
    private String gender;
    private String phone;

    @JsonIgnore
    private String idCardHash;

    /** 归档前花名册状态：1 正常 / 0 停用 */
    private Integer originalStatus;

    /** 原社团ID列表，逗号分隔（与 teamRoles 顺序一一对应） */
    private String teamIds;

    /** 原社团角色列表，逗号分隔：0 普通成员 / 2 社长 / 3 指导教师 */
    private String teamRoles;

    /** 原社团名称，顿号分隔（仅展示） */
    private String teamNames;

    /** 清除原因：导入文件名 / 手动清除 / 批量勾选 */
    private String reason;

    /**
     * 归档批次号（v1.12）：同一次导入/勾选清除生成同一个批次号，
     * 归档页可按批次查找并「批量恢复」整批学生。
     */
    private String batchId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date archivedAt;

    private Long archivedBy;
    private String archivedByName;
}
