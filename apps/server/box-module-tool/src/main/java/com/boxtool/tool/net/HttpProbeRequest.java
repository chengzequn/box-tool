package com.boxtool.tool.net;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * HTTP 探测请求。
 */
@Data
public class HttpProbeRequest {

    /**
     * 目标地址，仅支持 http/https
     */
    @NotBlank(message = "请填写目标地址")
    @Size(max = 2048, message = "地址过长")
    private String url;

    /**
     * 请求方法，默认 GET
     */
    private ProbeMethod method = ProbeMethod.GET;

    /**
     * 是否跟随重定向，默认跟随
     */
    private boolean followRedirects = true;
}
