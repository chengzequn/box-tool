package com.boxtool.tool.imagepdf;

import lombok.Data;

/**
 * 图片转 PDF 的请求参数，前端以 JSON 字符串放在 multipart 的 {@code options} 字段中。
 */
@Data
public class ImagePdfOptions {

    /**
     * 页尺寸，默认 A4
     */
    private PdfPageSize pageSize = PdfPageSize.A4;

    /**
     * 页面方向，默认按图片自动判断
     */
    private PdfOrientation orientation = PdfOrientation.AUTO;

    /**
     * 页边距（毫米），0 - 50
     */
    private float marginMm = 10f;

    /**
     * 图片适应方式，默认等比完整显示
     */
    private PdfImageFit fit = PdfImageFit.CONTAIN;

    /**
     * 输出文件名（可含 .pdf 后缀），为空时由服务端生成
     */
    private String fileName;
}
