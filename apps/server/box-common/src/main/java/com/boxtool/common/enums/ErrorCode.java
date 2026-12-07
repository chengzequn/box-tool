package com.boxtool.common.enums;

/**
 * 全局错误码。
 *
 * <p>区间约定：0 表示成功；4xx/5xx 与 HTTP 语义对齐；1xxx 为工具业务错误，后续新增工具按百位分段。</p>
 */
public enum ErrorCode {

    SUCCESS(0, "成功"),

    BAD_REQUEST(400, "请求参数不正确"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "没有该操作权限"),
    NOT_FOUND(404, "请求的资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),
    INTERNAL_ERROR(500, "系统异常，请稍后重试"),

    FILE_EMPTY(1001, "上传文件不能为空"),
    FILE_TYPE_NOT_SUPPORTED(1002, "不支持的图片格式，仅支持 JPG/PNG/BMP/GIF"),
    FILE_TOO_LARGE(1003, "单个文件大小超出限制"),
    FILE_COUNT_EXCEEDED(1004, "文件数量超出限制"),
    QUOTA_EXCEEDED(1005, "今日转换次数已用完，请明天再来"),
    CONVERT_FAILED(1006, "转换失败，请更换图片后重试"),
    FILE_EXPIRED(1007, "文件不存在或已过期，请重新转换"),
    TARGET_NOT_ALLOWED(1008, "目标地址不允许探测"),
    NETWORK_ERROR(1009, "探测失败，请检查目标地址或网络"),
    PDF_ENCRYPTED(1010, "PDF 已加密，暂不支持处理"),
    PAGE_RANGE_INVALID(1011, "页码范围不正确"),
    IMAGE_DECODE_FAILED(1012, "图片解析失败，请更换图片后重试"),
    PLATFORM_NOT_SUPPORTED(1013, "该功能仅支持在 Windows 本机使用"),
    EXTENSION_ID_INVALID(1014, "扩展 ID 不合法，应为 32 位 a-p 字符"),
    POLICY_WRITE_FAILED(1015, "写入注册表策略失败，请检查管理员授权");

    private final int code;

    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
