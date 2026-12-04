package com.boxtool.tool.image;

import lombok.Data;

/**
 * 图片尺寸调整参数，前端以 JSON 字符串放在 multipart 的 {@code options} 字段中。
 */
@Data
public class ImageResizeOptions {

    /**
     * 目标宽度（像素），0 表示按比例由高度推导
     */
    private int width = 0;

    /**
     * 目标高度（像素），0 表示按比例由宽度推导
     */
    private int height = 0;

    /**
     * 是否保持宽高比，true 时按目标框等比缩放
     */
    private boolean keepRatio = true;

    /**
     * 是否允许放大，false 时目标尺寸大于原图则保持原尺寸
     */
    private boolean allowUpscale = false;

    /**
     * 输出格式，默认跟随原图
     */
    private ImageFormat format = ImageFormat.AUTO;

    /**
     * 输出文件名（不含扩展名），为空时由服务端生成
     */
    private String fileName;
}
