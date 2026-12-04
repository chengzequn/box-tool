package com.boxtool.tool.support;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import lombok.extern.slf4j.Slf4j;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

/**
 * EXIF 方向处理：手机拍摄的 JPEG 常带有 Orientation 标记，Java 读取像素时不会自动旋转，
 * 这里按标记纠正方向，避免输出图片横躺。
 */
@Slf4j
public final class ImageExifSupport {

    private static final int ORIENTATION_NORMAL = 1;

    /**
     * 未旋转时的基准方向
     */
    private static final int ORIENTATION_MIN_TRANSFORMED = 2;

    private static final int ORIENTATION_MAX = 8;

    private ImageExifSupport() {
    }

    /**
     * 读取 EXIF Orientation 标记。
     *
     * @param content 图片字节
     * @return Orientation 值，读取失败或无标记时返回 1
     */
    public static int readOrientation(byte[] content) {
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(content));
            ExifIFD0Directory directory = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (directory != null && directory.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                return directory.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            }
        } catch (Exception ex) {
            log.debug("读取 EXIF 方向失败，按原始方向处理", ex);
        }
        return ORIENTATION_NORMAL;
    }

    /**
     * 按 EXIF Orientation 纠正图片方向。
     *
     * @param source      原图
     * @param orientation EXIF Orientation 值
     * @return 纠正后的图片；无需纠正时返回原图
     */
    public static BufferedImage applyOrientation(BufferedImage source, int orientation) {
        if (orientation < ORIENTATION_MIN_TRANSFORMED || orientation > ORIENTATION_MAX) {
            return source;
        }
        int width = source.getWidth();
        int height = source.getHeight();
        boolean swapAxis = orientation >= 5;
        BufferedImage target = new BufferedImage(swapAxis ? height : width, swapAxis ? width : height,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, target.getWidth(), target.getHeight());
            graphics.drawImage(source, buildTransform(orientation, width, height), null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    /**
     * 根据 Orientation 构造坐标变换矩阵。
     *
     * @param orientation EXIF Orientation 值
     * @param width       原图宽
     * @param height      原图高
     * @return 仿射变换
     */
    private static AffineTransform buildTransform(int orientation, int width, int height) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
            default -> new AffineTransform();
        };
    }
}
