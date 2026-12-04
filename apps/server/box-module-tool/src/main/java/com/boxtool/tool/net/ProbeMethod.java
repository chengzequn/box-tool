package com.boxtool.tool.net;

/**
 * HTTP 探测使用的请求方法。
 */
public enum ProbeMethod {

    /**
     * 获取响应头与状态码
     */
    GET,

    /**
     * 仅获取响应头
     */
    HEAD
}
