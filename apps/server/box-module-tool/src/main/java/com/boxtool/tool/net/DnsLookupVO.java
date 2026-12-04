package com.boxtool.tool.net;

import java.util.List;

/**
 * DNS 查询结果。
 *
 * @param domain     查询域名
 * @param recordType 记录类型
 * @param records    解析记录
 * @param elapsedMs  耗时（毫秒）
 */
public record DnsLookupVO(String domain, String recordType, List<String> records, long elapsedMs) {
}
