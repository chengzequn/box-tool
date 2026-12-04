package com.boxtool.tool.pdf;

/**
 * PDF 拆分模式。
 */
public enum PdfSplitMode {

    /**
     * 每页单独生成一个 PDF
     */
    EVERY_PAGE,

    /**
     * 按指定页码范围分组生成 PDF
     */
    RANGE
}
