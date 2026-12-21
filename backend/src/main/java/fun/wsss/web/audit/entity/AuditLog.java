package fun.wsss.web.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/**
 * 操作审计日志
 *
 * @author Wsssfun
 */
@Data
@TableName("audit_log")
public class AuditLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String username;

    /** HTTP 方法 */
    private String method;

    /** 请求路径（不含查询参数） */
    private String path;

    private String ip;

    /** HTTP 状态码 */
    private Integer status;

    /** 处理耗时（毫秒） */
    private Integer durationMs;

    /** 具体操作：控制器.方法（如 UserController.login）或备注 */
    private String action;

    /** 业务返回码（ResultVo.code，200=成功；401/403/500 等为失败） */
    private Integer bizCode;

    /** 返回给用户的结果说明/失败原因 */
    private String resultMsg;

    /** 未处理异常的类型与消息（完整堆栈在服务端日志文件） */
    private String errorDetail;

    /** 客户端信息（版本/平台，来自请求头 X-Client-Info） */
    private String clientInfo;

    /** 查询参数（密码/令牌/身份证等敏感键已脱敏） */
    private String queryString;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
