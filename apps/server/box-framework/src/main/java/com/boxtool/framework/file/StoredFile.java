package com.boxtool.framework.file;

import java.time.Instant;

/**
 * 已保存文件的元信息。
 *
 * @param token       访问令牌（下载路径使用）
 * @param fileName    安全文件名
 * @param contentType 内容类型
 * @param size        字节数
 * @param expiresAt   过期时间
 */
public record StoredFile(String token, String fileName, String contentType, long size, Instant expiresAt) {
}
