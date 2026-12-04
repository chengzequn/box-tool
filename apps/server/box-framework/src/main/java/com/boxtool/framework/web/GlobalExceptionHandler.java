package com.boxtool.framework.web;

import com.boxtool.common.api.CommonResult;
import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * 全局异常处理器：所有异常统一转换为 {@code CommonResult}，不向前端暴露原始堆栈。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 业务异常。
     *
     * @param ex 业务异常
     * @return 统一错误响应
     */
    @ExceptionHandler(ServiceException.class)
    public CommonResult<Void> handleServiceException(ServiceException ex) {
        log.warn("业务异常 code:{}, msg:{}", ex.getCode(), ex.getMessage());
        return CommonResult.error(ex.getCode(), ex.getMessage());
    }

    /**
     * 参数绑定/校验失败。
     *
     * @param ex 绑定异常
     * @return 统一错误响应
     */
    @ExceptionHandler(BindException.class)
    public CommonResult<Void> handleBindException(BindException ex) {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String message = fieldError == null ? ErrorCode.BAD_REQUEST.getMessage() : fieldError.getDefaultMessage();
        log.warn("参数校验失败: {}", message);
        return CommonResult.error(ErrorCode.BAD_REQUEST.getCode(), message);
    }

    /**
     * 方法参数约束校验失败。
     *
     * @param ex 约束异常
     * @return 统一错误响应
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public CommonResult<Void> handleConstraintViolationException(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations().stream()
                .findFirst()
                .map(ConstraintViolation::getMessage)
                .orElse(ErrorCode.BAD_REQUEST.getMessage());
        log.warn("参数约束校验失败: {}", message);
        return CommonResult.error(ErrorCode.BAD_REQUEST.getCode(), message);
    }

    /**
     * 缺少请求参数或表单部件。
     *
     * @param ex 缺失异常
     * @return 统一错误响应
     */
    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class})
    public CommonResult<Void> handleMissingParameterException(Exception ex) {
        log.warn("缺少必要请求参数: {}", ex.getMessage());
        return CommonResult.error(ErrorCode.BAD_REQUEST.getCode(), "缺少必要的请求参数");
    }

    /**
     * 请求体解析失败：JSON 格式错误或枚举取值非法。
     *
     * @param ex 解析异常
     * @return 统一错误响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public CommonResult<Void> handleMessageNotReadableException(HttpMessageNotReadableException ex) {
        log.warn("请求体解析失败: {}", ex.getMessage());
        return CommonResult.error(ErrorCode.BAD_REQUEST.getCode(), "请求参数格式不正确");
    }

    /**
     * 上传文件超出容器限制。
     *
     * @param ex 超限异常
     * @return 统一错误响应
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public CommonResult<Void> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex) {
        log.warn("上传文件超出大小限制: {}", ex.getMessage());
        return CommonResult.error(ErrorCode.FILE_TOO_LARGE.getCode(), "上传文件总大小超出限制");
    }

    /**
     * 请求方法不支持。
     *
     * @param ex 方法不支持异常
     * @return 统一错误响应
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public CommonResult<Void> handleMethodNotSupportedException(HttpRequestMethodNotSupportedException ex) {
        log.warn("请求方法不支持: {}", ex.getMessage());
        return CommonResult.error(ErrorCode.METHOD_NOT_ALLOWED);
    }

    /**
     * 兜底异常：记录完整堆栈，仅向调用方返回通用提示。
     *
     * @param ex 未预期异常
     * @return 统一错误响应
     */
    @ExceptionHandler(Exception.class)
    public CommonResult<Void> handleException(Exception ex) {
        log.error("系统未预期异常", ex);
        return CommonResult.error(ErrorCode.INTERNAL_ERROR);
    }
}
