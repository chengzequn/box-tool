package com.boxtool.tool.net;

import java.util.List;

/**
 * 端口检测结果。
 *
 * @param host      目标主机
 * @param elapsedMs 总耗时（毫秒）
 * @param results   各端口结果
 */
public record PortCheckVO(String host, long elapsedMs, List<PortResultItem> results) {
}
