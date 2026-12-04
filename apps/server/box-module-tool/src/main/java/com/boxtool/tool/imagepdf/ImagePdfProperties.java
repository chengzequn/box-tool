package com.boxtool.tool.imagepdf;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 图片转 PDF 限制配置，对应 application.yml 中的 {@code box.image-pdf.*}。
 */
@Data
@ConfigurationProperties(prefix = "box.image-pdf")
public class ImagePdfProperties {

    /**
     * 单次最多图片数量
     */
    private int maxFiles = 20;

    /**
     * 单张图片最大体积（MB）
     */
    private int maxFileSizeMb = 20;

    /**
     * 页边距上限（毫米）
     */
    private float maxMarginMm = 50f;
}
