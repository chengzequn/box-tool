package com.boxtool.tool.pdf;

import lombok.Data;

/**
 * PDF 拆分参数。
 */
@Data
public class PdfSplitOptions {

    /**
     * 拆分模式，默认每页一个文件
     */
    private PdfSplitMode mode = PdfSplitMode.EVERY_PAGE;

    /**
     * 页码范围，形如 {@code 1-3,5}，仅 RANGE 模式生效
     */
    private String ranges;

    /**
     * 输出文件名（不含扩展名），为空时由服务端生成
     */
    private String fileName;
}
