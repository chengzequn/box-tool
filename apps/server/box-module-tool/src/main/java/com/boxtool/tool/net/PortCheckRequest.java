package com.boxtool.tool.net;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 端口检测请求。
 */
@Data
public class PortCheckRequest {

    /**
     * 目标主机（域名或 IP）
     */
    @NotBlank(message = "请填写目标主机")
    @Size(max = 255, message = "主机名过长")
    private String host;

    /**
     * 待检测端口
     */
    @NotEmpty(message = "请至少填写一个端口")
    @Size(max = 16, message = "单次最多检测 16 个端口")
    private List<@Min(value = 1, message = "端口需在 1-65535 之间")
            @Max(value = 65535, message = "端口需在 1-65535 之间") Integer> ports;

    /**
     * 连接超时（毫秒），为空时使用服务端默认值
     */
    @Min(value = 200, message = "超时时间不能小于 200ms")
    @Max(value = 10000, message = "超时时间不能超过 10000ms")
    private Integer timeoutMs;
}
