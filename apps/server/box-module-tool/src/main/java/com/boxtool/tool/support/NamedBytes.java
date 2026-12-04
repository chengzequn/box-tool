package com.boxtool.tool.support;

/**
 * 待打包的文件条目。
 *
 * @param name    压缩包内文件名
 * @param content 文件字节
 */
public record NamedBytes(String name, byte[] content) {
}
