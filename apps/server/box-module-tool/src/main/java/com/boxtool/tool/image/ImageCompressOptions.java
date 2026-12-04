package com.boxtool.tool.image;

import lombok.Data;

/**
 * 图片压缩参数，前端以 JSON 字符串放在 multipart 的 {@code options} 字段中。
 */
@Data
public class ImageCompressOptions {

    /**
     * 压缩质量（10 - 100），仅对 JPEG 生效
     */
    private int quality = 80;

    /**
     * 输出格式，默认跟随原图
     */
    private ImageFormat format = ImageFormat.AUTO;

    /**
     * 输出文件名（不含扩展名），为空时由服务端生成
     */
    private String fileName;
}
