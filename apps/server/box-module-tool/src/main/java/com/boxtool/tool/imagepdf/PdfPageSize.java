package com.boxtool.tool.imagepdf;

/**
 * PDF 页尺寸。{@link #AUTO} 表示按图片原始像素（96 DPI）计算页面大小。
 */
public enum PdfPageSize {

    A4(210f, 297f),
    A5(148f, 210f),
    LETTER(215.9f, 279.4f),
    AUTO(0f, 0f);

    private final float widthMm;

    private final float heightMm;

    PdfPageSize(float widthMm, float heightMm) {
        this.widthMm = widthMm;
        this.heightMm = heightMm;
    }

    public float getWidthMm() {
        return widthMm;
    }

    public float getHeightMm() {
        return heightMm;
    }
}
