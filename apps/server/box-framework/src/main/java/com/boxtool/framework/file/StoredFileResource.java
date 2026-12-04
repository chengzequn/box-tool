package com.boxtool.framework.file;

import java.nio.file.Path;

/**
 * 可读取的文件资源，用于下载响应组装。
 *
 * @param path        实际存储路径
 * @param fileName    下载文件名
 * @param contentType 内容类型
 * @param size        字节数
 */
public record StoredFileResource(Path path, String fileName, String contentType, long size) {
}
