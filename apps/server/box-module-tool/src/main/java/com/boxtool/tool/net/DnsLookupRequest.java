package com.boxtool.tool.net;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DNS 查询请求。
 */
@Data
public class DnsLookupRequest {

    /**
     * 域名，末尾点号会被自动去除
     */
    @NotBlank(message = "请填写域名")
    @Size(max = 253, message = "域名过长")
    @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "域名只能包含字母、数字、点、下划线与横线")
    private String domain;

    /**
     * 记录类型，默认 A
     */
    private DnsRecordType recordType = DnsRecordType.A;
}
