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
     * 字号（像素）
     */
    private int fontSize = 32;

    /**
     * 文字颜色，#RRGGBB 格式
     */
    private String color = "#FFFFFF";

    /**
     * 不透明度（5 - 100）
     */
    private int opacity = 55;

    /**
     * 水印位置
     */
    private WatermarkPosition position = WatermarkPosition.BOTTOM_RIGHT;

    /**
     * 距图片边缘的留白（像素）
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
