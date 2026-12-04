package com.boxtool.tool.support;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * PDF 处理类工具的限制，对应 application.yml 中的 {@code box.pdf.*}。
 */
@Data
@ConfigurationProperties(prefix = "box.pdf")
public class PdfToolProperties {

    /**
     * 单次最多 PDF 数量
     */
    private int maxFiles = 20;

    /**
     * 单个 PDF 最大体积（MB）
     */
    private int maxFileSizeMb = 50;

    /**
     * 单个 PDF 最大页数
     */
    private int maxPages = 500;

    /**
     * PDF 转图片单次最多渲染页数（渲染耗时与内存随页数线性增长）
     */
    private int maxRenderPages = 200;

    /**
     * 渲染 DPI 下限
     */
    private int dpiMin = 72;

    /**
     * 渲染 DPI 上限
     */
    private int dpiMax = 300;
}
