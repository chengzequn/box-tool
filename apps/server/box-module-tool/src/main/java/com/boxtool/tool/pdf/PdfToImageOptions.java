package com.boxtool.tool.pdf;

import com.boxtool.tool.image.ImageFormat;
import lombok.Data;

/**
 * PDF 转图片参数。
 */
@Data
public class PdfToImageOptions {

    /**
     * 渲染 DPI（72 - 300）
     */
    private int dpi = 150;

    /**
     * 输出图片格式，AUTO 等价于 PNG
     */
    private ImageFormat format = ImageFormat.PNG;

    /**
     * 输出文件名（不含扩展名），为空时由服务端生成
     */
    private String fileName;
}
