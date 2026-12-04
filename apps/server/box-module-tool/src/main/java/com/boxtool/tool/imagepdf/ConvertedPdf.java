package com.boxtool.tool.imagepdf;

/**
 * 转换结果。
 *
 * @param content   PDF 字节内容
 * @param pageCount 页数
 */
public record ConvertedPdf(byte[] content, int pageCount) {
}
