package com.boxtool.tool.net;

/**
 * 单个端口的检测结果。
 *
 * @param port      端口号
 * @param open      是否可连接
 * @param elapsedMs 耗时（毫秒）
 * @param message   结论说明
 */
public record PortResultItem(int port, boolean open, long elapsedMs, String message) {
}
