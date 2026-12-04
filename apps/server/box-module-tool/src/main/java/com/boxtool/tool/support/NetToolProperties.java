package com.boxtool.tool.support;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 网络探测类工具的限制，对应 application.yml 中的 {@code box.net.*}。
 */
@Data
@ConfigurationProperties(prefix = "box.net")
public class NetToolProperties {

    /**
     * TCP 连接超时（毫秒）
     */
    private int connectTimeoutMs = 3000;

    /**
     * 单次最多检测端口数量
     */
    private int maxPorts = 16;

    /**
     * HTTP 探测最多跟随的重定向次数
     */
    private int maxRedirects = 5;

    /**
     * 是否允许探测内网/本机地址。
     *
     * <p>本地工具箱默认开启；部署到公网应关闭，否则等于对外提供内网扫描能力。</p>
     */
    private boolean allowPrivateTarget = true;
}
