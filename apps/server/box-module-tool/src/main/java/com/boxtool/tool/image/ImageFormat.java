package com.boxtool.tool.image;

import com.boxtool.common.util.FileTypeUtils;

import java.util.Locale;

/**
 * 输出图片格式。
 */
public enum ImageFormat {

    /**
     * 跟随原图：JPEG 保持 JPEG，其余统一输出 PNG
     */
    AUTO,

    /**
     * JPEG，有损压缩，体积更小，不支持透明
     */
    JPEG,

    /**
     * PNG，无损压缩，保留透明通道
     */
    PNG;

    /**
     * 解析实际输出格式。
     *
     * @param requested 请求格式
     * @param fileName  原始文件名
     * @return 实际输出格式，必定为 JPEG 或 PNG
     */
    public static ImageFormat resolve(ImageFormat requested, String fileName) {
        if (requested == JPEG || requested == PNG) {
            return requested;
        }
        return FileTypeUtils.isJpeg(fileName) ? JPEG : PNG;
    }

    /**
     * 输出扩展名（不含点号）。
     *
     * @return 扩展名
     */
    public String extension() {
        return JPEG == this ? "jpg" : "png";
    }

    /**
     * 输出内容类型。
     *
     * @return 内容类型
     */
    public String contentType() {
        return JPEG == this ? FileTypeUtils.JPEG_CONTENT_TYPE : FileTypeUtils.PNG_CONTENT_TYPE;
    }

    /**
     * 输出格式用于文件名的后缀描述。
     *
     * @return 小写格式名
     */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
