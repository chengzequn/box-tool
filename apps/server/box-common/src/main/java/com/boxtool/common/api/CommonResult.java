package com.boxtool.common.api;

import com.boxtool.common.enums.ErrorCode;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * 统一响应结构，与芋道源码的 CommonResult 保持一致，便于后续接入其网关与前端。
 *
 * @param <T> 业务数据类型
 */
@Data
@Accessors(chain = true)
public class CommonResult<T> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 成功状态码
     */
    public static final int CODE_SUCCESS = 0;

    private int code;

    private String msg;

    private T data;

    /**
     * 构造成功响应。
     *
     * @param data 业务数据
     * @param <T>  业务数据类型
     * @return 成功响应
     */
    public static <T> CommonResult<T> success(T data) {
        return new CommonResult<T>().setCode(CODE_SUCCESS).setMsg(ErrorCode.SUCCESS.getMessage()).setData(data);
    }

    /**
     * 构造无数据的成功响应。
     *
     * @param <T> 业务数据类型
     * @return 成功响应
     */
    public static <T> CommonResult<T> success() {
        return success(null);
    }

    /**
     * 构造错误响应。
     *
     * @param code 错误码
     * @param msg  错误提示
     * @param <T>  业务数据类型
     * @return 错误响应
     */
    public static <T> CommonResult<T> error(int code, String msg) {
        return new CommonResult<T>().setCode(code).setMsg(msg);
    }

    /**
     * 构造错误响应。
     *
     * @param errorCode 错误码枚举
     * @param <T>       业务数据类型
     * @return 错误响应
     */
    public static <T> CommonResult<T> error(ErrorCode errorCode) {
        return error(errorCode.getCode(), errorCode.getMessage());
    }

    /**
     * 判断当前响应是否为成功响应。
     *
     * @return true 表示成功
     */
    public boolean isSuccess() {
        return this.code == CODE_SUCCESS;
    }
}
