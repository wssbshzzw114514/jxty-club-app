package fun.wsss.config.exception;

import fun.wsss.config.interceptor.AuditContext;
import fun.wsss.status.StatusCode;
import fun.wsss.utils.ResultUtils;
import fun.wsss.utils.ResultVo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常处理器
 *
 * <p><b>v1.9：面向普通师生</b>。返回给前端的永远是一句能看懂的中文，
 * 英文异常、SQL、堆栈、类名一律只写日志。每条错误都能对应一句“我该怎么做”。
 *
 * @author Wsssfun
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务校验异常：message 由业务代码自己写的中文提示，可以直接返回
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResultVo handleIllegalArgument(IllegalArgumentException e) {
        log.info("业务校验未通过：{}", e.getMessage());
        String msg = e.getMessage();
        return ResultUtils.error(msg == null || msg.isBlank() ? "提交的内容不符合要求，请检查后重试" : msg,
                StatusCode.BAD_REQUEST);
    }

    /**
     * 缺少必填参数
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResultVo handleMissingParam(MissingServletRequestParameterException e) {
        log.info("缺少请求参数：{}", e.getParameterName());
        return ResultUtils.error("缺少必填内容「" + e.getParameterName() + "」，请补全后重试",
                StatusCode.BAD_REQUEST);
    }

    /**
     * 缺少上传文件
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResultVo handleMissingPart(MissingServletRequestPartException e) {
        log.info("缺少上传内容：{}", e.getRequestPartName());
        return ResultUtils.error("请先选择要上传的文件", StatusCode.BAD_REQUEST);
    }

    /**
     * 参数类型不对（例如把文字填到了数字框里）
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResultVo handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.info("参数类型不匹配：{}", e.getName());
        return ResultUtils.error("「" + e.getName() + "」的格式不正确，请检查后重试", StatusCode.BAD_REQUEST);
    }

    /**
     * 请求体不是合法 JSON
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResultVo handleUnreadable(HttpMessageNotReadableException e) {
        log.info("请求体解析失败：{}", e.getMessage());
        return ResultUtils.error("提交的数据格式不正确，请刷新页面后重试", StatusCode.BAD_REQUEST);
    }

    /**
     * 上传文件超过大小限制
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResultVo handleTooLarge(MaxUploadSizeExceededException e) {
        log.info("上传文件超过大小限制：{}", e.getMessage());
        return ResultUtils.error("文件太大了，单个文件请控制在 5MB 以内", StatusCode.BAD_REQUEST);
    }

    /**
     * 唯一键冲突（重复的班级姓名、手机号、账号名等）
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResultVo handleDuplicate(DuplicateKeyException e) {
        log.info("唯一键冲突：{}", e.getMessage());
        return ResultUtils.error("数据重复：该记录已存在，请勿重复添加", StatusCode.BAD_REQUEST);
    }

    /**
     * 数据完整性：必填未填 / 关联数据不存在
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResultVo handleIntegrity(DataIntegrityViolationException e, HttpServletRequest request) {
        log.warn("数据完整性校验失败", e);
        AuditContext.markError(request, e);
        return ResultUtils.error("数据不完整或与已有数据冲突，请检查必填项后重试", StatusCode.BAD_REQUEST);
    }

    /**
     * 请求方式不对（例如用 GET 调了只支持 POST 的接口）
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResultVo handleMethod(HttpRequestMethodNotSupportedException e) {
        log.info("请求方式不支持：{}", e.getMethod());
        return ResultUtils.error("当前操作方式不被支持，请刷新页面后重试", StatusCode.BAD_REQUEST);
    }

    /**
     * 访问了不存在的接口/页面：多半是浏览器缓存了旧版页面
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResultVo handleNoResource(NoResourceFoundException e) {
        log.info("资源不存在：{}", e.getResourcePath());
        return ResultUtils.error("请求的功能不存在，可能是服务端已更新，请刷新页面（Ctrl+F5）后重试",
                StatusCode.NOT_FOUND);
    }

    /**
     * 兜底：任何未预料的异常都不把英文细节暴露给用户
     */
    @ExceptionHandler(Exception.class)
    public ResultVo handleException(Exception e, HttpServletRequest request) {
        // 完整堆栈写入服务端日志文件（含 logs/club-server.log）；审计表只存一行摘要
        log.error("未处理的异常 {} {}：{}", request.getMethod(), request.getRequestURI(), e.toString(), e);
        AuditContext.markError(request, e);
        return ResultUtils.error("服务器处理失败，请稍后重试；若持续失败请联系管理员", StatusCode.ERROR);
    }
}
