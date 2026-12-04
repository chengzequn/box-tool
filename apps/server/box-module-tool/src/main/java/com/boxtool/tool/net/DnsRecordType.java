package com.boxtool.tool.net;

/**
 * 支持的 DNS 记录类型。
 */
public enum DnsRecordType {

    /**
     * IPv4 地址
     */
    A,

    /**
     * IPv6 地址
     */
    AAAA,

    /**
     * 别名
     */
    CNAME,

    /**
     * 邮件交换记录
     */
    MX,

    /**
     * 文本记录
     */
    TXT,

    /**
     * 名称服务器
     */
    NS
}
