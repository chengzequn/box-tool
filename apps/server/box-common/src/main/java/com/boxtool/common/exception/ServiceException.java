package com.boxtool.common.exception;

import com.boxtool.common.enums.ErrorCode;
import lombok.Getter;

import java.io.Serial;

/**
 * 业务异常，由全局异常处理器统一转换为 {@code CommonResult}，不向前端暴露堆栈。
 */
@Getter
public class ServiceException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final int code;

    /**
     * 使用错误码默认提示构造异常。
     *
     * @param errorCode 错误码
     */
    public ServiceException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    /**
     * 使用自定义提示构造异常。
     *
     * @param errorCode 错误码
     * @param message   自定义提示，需为非敏感信息
     */
    public ServiceException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }

    /**
     * 使用错误码默认提示构造异常，并保留原始异常堆栈用于日志排查。
     *
     * @param errorCode 错误码
     * @param cause     原始异常
     */
    public ServiceException(ErrorCode errorCode, Throwable cause) {
        super(errorCode.getMessage(), cause);
        this.code = errorCode.getCode();
    }
}
