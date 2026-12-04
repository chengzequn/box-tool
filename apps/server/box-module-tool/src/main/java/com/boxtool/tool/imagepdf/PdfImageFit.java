package com.boxtool.tool.imagepdf;

/**
 * 图片在页面内的适应方式。
 */
public enum PdfImageFit {

    /**
     * 等比缩放至完整放入内容区，四周可能留白
     */
    CONTAIN,

    /**
     * 等比缩放至铺满内容区，超出部分裁切
     */
    COVER
}
