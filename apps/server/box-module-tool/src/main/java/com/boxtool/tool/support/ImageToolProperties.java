package com.boxtool.tool.support;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 图片处理类工具的公共限制，对应 application.yml 中的 {@code box.image.*}。
 */
@Data
@ConfigurationProperties(prefix = "box.image")
public class ImageToolProperties {

    /**
     * 单次最多图片数量
     */
    private int maxFiles = 20;

    /**
     * 单张图片最大体积（MB）
     */
    private int maxFileSizeMb = 20;

    /**
     * 压缩质量下限
     */
    private int qualityMin = 10;

    /**
     * 压缩质量上限
     */
    private int qualityMax = 100;

    /**
     * 尺寸调整的边长上限（像素）
     */
    private int maxDimension = 12000;

    /**
     * 尺寸调整的边长下限（像素）
     */
    private int minDimension = 16;

    /**
     * 水印字号上限（占图片宽度的百分比）
     */
    private double maxFontPercent = 20;

    /**
     * 水印不透明度下限（百分比）
     */
    private int minOpacity = 5;

    /**
     * 水印不透明度上限（百分比）
     */
    private int maxOpacity = 100;
}
