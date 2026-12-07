package com.boxtool.tool.image;

import lombok.Data;

/**
 * 图片水印参数，前端以 JSON 字符串放在 multipart 的 {@code options} 字段中。
 */
@Data
public class ImageWatermarkOptions {

    /**
     * 水印文字
     */
    private String text;

    /**
     * 排版方式，默认平铺铺满
     */
    private WatermarkMode mode = WatermarkMode.TILE;

    /**
     * 字号占图片宽度的百分比（1 - 20）
     */
    private double fontSizePercent = 5;

    /**
     * 平铺间距，相对字号大小的倍数（0.5 - 8）
     */
    private double spacing = 2;

    /**
     * 逆时针倾斜角度，单位度（0 - 90），仅平铺模式生效
     */
    private double angle = 30;

    /**
     * 文字颜色，#RRGGBB 格式
     */
    private String color = "#9CA3AF";

    /**
     * 不透明度（5 - 100）
     */
    private int opacity = 35;

    /**
     * 单条水印位置，仅单条模式生效
     */
    private WatermarkPosition position = WatermarkPosition.CENTER;

    /**
     * 单条水印距图片边缘的留白（像素），仅单条模式生效
     */
    private int padding = 24;

    /**
     * 输出格式，默认跟随原图
     */
    private ImageFormat format = ImageFormat.AUTO;

    /**
     * 输出文件名（不含扩展名），为空时由服务端生成
     */
    private String fileName;
}
