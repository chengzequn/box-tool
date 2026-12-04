package com.boxtool.tool.net;

import java.util.List;
import java.util.Map;

/**
 * HTTP 探测结果。
 *
 * @param status        最终状态码
 * @param finalUrl      最终地址（跟随重定向后）
 * @param elapsedMs     总耗时（毫秒）
 * @param redirects     重定向链路
 * @param headers       响应头
 * @param contentType   内容类型
 * @param contentLength 内容长度，未知时为 -1
 */
public record HttpProbeVO(int status,
                          String finalUrl,
                          long elapsedMs,
                          List<RedirectHop> redirects,
                          Map<String, List<String>> headers,
                          String contentType,
                          long contentLength) {
}
