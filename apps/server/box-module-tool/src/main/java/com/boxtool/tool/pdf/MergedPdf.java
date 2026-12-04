package com.boxtool.tool.pdf;

/**
 * PDF 合并结果。
 *
 * @param content   PDF 字节内容
 * @param pageCount 合并后页数
 */
public record MergedPdf(byte[] content, int pageCount) {
}
