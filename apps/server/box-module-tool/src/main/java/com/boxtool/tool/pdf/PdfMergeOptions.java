package com.boxtool.tool.pdf;

import lombok.Data;

/**
 * PDF 合并参数。
 */
@Data
public class PdfMergeOptions {

    /**
     * 输出文件名（不含扩展名），为空时由服务端生成
     */
    private String fileName;
}
