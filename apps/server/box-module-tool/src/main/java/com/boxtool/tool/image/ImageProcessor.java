package com.boxtool.tool.image;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.tool.support.ImageExifSupport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Set;

/**
 * 图片像素级处理器：解码（含 EXIF 方向纠正）、缩放、加水印与编码。
 *
 * <p>仅使用 JDK 自带的 ImageIO，不引入额外图形库。</p>
 */
@Slf4j
@Component
public class ImageProcessor {

    /**
     * 画布单边像素上限，避免超大图直接 OOM
     */
    private static final int MAX_CANVAS = 20000;

    /**
     * 水印字体候选，按优先级取第一个系统已安装的中文字体
     */
    private static final String[] PREFERRED_FONTS = {
            "Microsoft YaHei", "PingFang SC", "Noto Sans CJK SC", "SimHei", "SansSerif"};

    private static final int MIN_RENDER_FONT_SIZE = 10;

    private volatile String watermarkFontFamily;

    /**
     * 解码图片并按 EXIF 标记纠正方向。
     *
     * @param fileName 原始文件名，用于错误提示
     * @param content  图片字节
     * @return 位图
     */
    public BufferedImage decode(String fileName, byte[] content) {
        BufferedImage rawImage;
        try (InputStream inputStream = new ByteArrayInputStream(content)) {
            rawImage = ImageIO.read(inputStream);
        } catch (IOException ex) {
            log.warn("图片解码失败 file:{}", fileName, ex);
            throw new ServiceException(ErrorCode.IMAGE_DECODE_FAILED, "图片解析失败：" + fileName);
        }
        if (rawImage == null) {
            throw new ServiceException(ErrorCode.IMAGE_DECODE_FAILED, "文件无法解析为图片：" + fileName);
        }
        return ImageExifSupport.applyOrientation(rawImage, ImageExifSupport.readOrientation(content));
    }

    /**
     * 按目标格式编码。
     *
     * @param image   位图
     * @param format  输出格式
     * @param quality JPEG 质量（10 - 100）
     * @return 编码后的字节
     */
    public byte[] encode(BufferedImage image, ImageFormat format, int quality) {
        return ImageFormat.JPEG == format ? encodeJpeg(image, quality) : encodePng(image);
    }

    /**
     * 等比/非等比缩放。
     *
     * @param source      原图
     * @param targetWidth  目标宽度，0 表示由高度推导
     * @param targetHeight 目标高度，0 表示由宽度推导
     * @param keepRatio    是否保持宽高比
     * @param allowUpscale 是否允许放大
     * @return 缩放后的位图，尺寸未变化时返回原图
     */
    public BufferedImage resize(BufferedImage source, int targetWidth, int targetHeight,
                                boolean keepRatio, boolean allowUpscale) {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int[] size = resolveTargetSize(sourceWidth, sourceHeight, targetWidth, targetHeight, keepRatio);
        int width = size[0];
        int height = size[1];
        if (!allowUpscale && (width > sourceWidth || height > sourceHeight)) {
            width = Math.min(width, sourceWidth);
            height = Math.min(height, sourceHeight);
        }
        if (width == sourceWidth && height == sourceHeight) {
            return source;
        }
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    /**
     * 在图片上叠加文字水印。
     *
     * <p>平铺模式参考常见证照水印做法：字号按图片宽度百分比换算，绕画布中心逆时针旋转后
     * 按网格重复绘制，覆盖整张图片；单条模式按九宫格定位。</p>
     *
     * @param source  原图
     * @param options 水印参数
     * @return 加水印后的位图
     */
    public BufferedImage watermark(BufferedImage source, ImageWatermarkOptions options) {
        int width = source.getWidth();
        int height = source.getHeight();
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.drawImage(source, 0, 0, null);
            String text = options.getText();
            if (text == null || text.isBlank()) {
                return target;
            }
            int fontSize = Math.max(MIN_RENDER_FONT_SIZE,
                    (int) Math.round(width * options.getFontSizePercent() / 100.0));
            Font font = new Font(resolveFontFamily(), Font.BOLD, fontSize);
            FontMetrics metrics = graphics.getFontMetrics(font);
            float alpha = Math.min(1f, Math.max(0.01f, options.getOpacity() / 100f));
            graphics.setFont(font);
            graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            graphics.setColor(parseColor(options.getColor()));

            if (options.getMode() == WatermarkMode.TILE) {
                drawTiled(graphics, text, metrics, width, height, fontSize, options);
            } else {
                drawSingle(graphics, text, metrics, width, height, options);
            }
        } finally {
            graphics.dispose();
        }
        return target;
    }

    /**
     * 绕画布中心旋转后按网格平铺文字，使用旋转后的外接范围保证四角也被覆盖。
     *
     * @param graphics 画布
     * @param text     水印文字
     * @param metrics  字体度量
     * @param width    画布宽
     * @param height   画布高
     * @param fontSize 字号像素
     * @param options  水印参数
     */
    private void drawTiled(Graphics2D graphics, String text, FontMetrics metrics, int width, int height,
                           int fontSize, ImageWatermarkOptions options) {
        double radians = Math.toRadians(options.getAngle());
        double cos = Math.abs(Math.cos(radians));
        double sin = Math.abs(Math.sin(radians));
        int textWidth = metrics.stringWidth(text);
        double xStep = Math.max(1, textWidth + fontSize * options.getSpacing());
        double yStep = Math.max(1, fontSize + fontSize * options.getSpacing() * 0.6);
        double halfWidth = (width * cos + height * sin) / 2 + textWidth;
        double halfHeight = (width * sin + height * cos) / 2 + fontSize;
        float baselineOffset = (metrics.getAscent() - metrics.getDescent()) / 2f;

        Graphics2D tileGraphics = (Graphics2D) graphics.create();
        try {
            tileGraphics.translate(width / 2.0, height / 2.0);
            tileGraphics.rotate(-radians);
            for (double y = -halfHeight; y <= halfHeight; y += yStep) {
                for (double x = -halfWidth; x <= halfWidth; x += xStep) {
                    tileGraphics.drawString(text, (float) (x - textWidth / 2.0), (float) (y + baselineOffset));
                }
            }
        } finally {
            tileGraphics.dispose();
        }
    }

    /**
     * 绘制单条水印，按九宫格位置与边距定位。
     *
     * @param graphics 画布
     * @param text     水印文字
     * @param metrics  字体度量
     * @param width    画布宽
     * @param height   画布高
     * @param options  水印参数
     */
    private void drawSingle(Graphics2D graphics, String text, FontMetrics metrics, int width, int height,
                            ImageWatermarkOptions options) {
        int textWidth = metrics.stringWidth(text);
        int textHeight = metrics.getHeight();
        int padding = Math.max(options.getPadding(), 0);
        int x = resolveX(options.getPosition(), width, textWidth, padding);
        int y = resolveY(options.getPosition(), height, textHeight, padding) + metrics.getAscent();
        graphics.drawString(text, x, y);
    }

    /**
     * 计算缩放目标尺寸。
     *
     * @param sourceWidth  原宽
     * @param sourceHeight 原高
     * @param targetWidth  目标宽
     * @param targetHeight 目标高
     * @param keepRatio    是否保持宽高比
     * @return [目标宽, 目标高]
     */
    private int[] resolveTargetSize(int sourceWidth, int sourceHeight, int targetWidth, int targetHeight,
                                    boolean keepRatio) {
        int width = targetWidth > 0 ? targetWidth : 0;
        int height = targetHeight > 0 ? targetHeight : 0;
        if (width <= 0 && height <= 0) {
            return new int[]{sourceWidth, sourceHeight};
        }
        if (keepRatio) {
            if (width <= 0) {
                width = (int) Math.round(sourceWidth * (double) height / sourceHeight);
            } else if (height <= 0) {
                height = (int) Math.round(sourceHeight * (double) width / sourceWidth);
            } else {
                double scale = Math.min(width / (double) sourceWidth, height / (double) sourceHeight);
                width = (int) Math.round(sourceWidth * scale);
                height = (int) Math.round(sourceHeight * scale);
            }
        } else {
            width = width <= 0 ? sourceWidth : width;
            height = height <= 0 ? sourceHeight : height;
        }
        return new int[]{clamp(width), clamp(height)};
    }

    /**
     * 限制画布尺寸在合法区间。
     *
     * @param value 像素值
     * @return 合法值
     */
    private int clamp(int value) {
        return Math.max(1, Math.min(value, MAX_CANVAS));
    }

    /**
     * 计算水印横向起点。
     *
     * @param position  水印位置
     * @param width     画布宽
     * @param textWidth 文本宽
     * @param padding   留白
     * @return 横坐标
     */
    private int resolveX(WatermarkPosition position, int width, int textWidth, int padding) {
        return switch (position) {
            case TOP_LEFT, CENTER_LEFT, BOTTOM_LEFT -> padding;
            case TOP_RIGHT, CENTER_RIGHT, BOTTOM_RIGHT -> Math.max(padding, width - textWidth - padding);
            default -> Math.max(padding, (width - textWidth) / 2);
        };
    }

    /**
     * 计算水印纵向起点（文本顶部）。
     *
     * @param position   水印位置
     * @param height     画布高
     * @param textHeight 文本高
     * @param padding    留白
     * @return 纵坐标
     */
    private int resolveY(WatermarkPosition position, int height, int textHeight, int padding) {
        return switch (position) {
            case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> padding;
            case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT ->
                    Math.max(padding, height - textHeight - padding);
            default -> Math.max(padding, (height - textHeight) / 2);
        };
    }

    /**
     * 解析 #RRGGBB 颜色，非法值回落白色。
     *
     * @param value 颜色字符串
     * @return 颜色
     */
    private Color parseColor(String value) {
        if (value == null || value.isBlank()) {
            return Color.WHITE;
        }
        try {
            return Color.decode(value);
        } catch (NumberFormatException ex) {
            return Color.WHITE;
        }
    }

    /**
     * 选取可用的中文字体。
     *
     * @return 字体族名称
     */
    private String resolveFontFamily() {
        String cached = watermarkFontFamily;
        if (cached != null) {
            return cached;
        }
        Set<String> available = Set.copyOf(Arrays.asList(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String candidate : PREFERRED_FONTS) {
            if (available.contains(candidate)) {
                watermarkFontFamily = candidate;
                return candidate;
            }
        }
        watermarkFontFamily = Font.SANS_SERIF;
        return watermarkFontFamily;
    }

    /**
     * 编码为 JPEG，先合成为 RGB 以消除透明通道。
     *
     * @param image   位图
     * @param quality 质量（10 - 100）
     * @return JPEG 字节
     */
    private byte[] encodeJpeg(BufferedImage image, int quality) {
        BufferedImage rgbImage = new BufferedImage(image.getWidth(), image.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgbImage.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam writeParam = writer.getDefaultWriteParam();
        writeParam.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        writeParam.setCompressionQuality(Math.min(1f, Math.max(0.05f, quality / 100f)));
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(imageOutput);
            writer.write(null, new IIOImage(rgbImage, null, null), writeParam);
            return output.toByteArray();
        } catch (IOException ex) {
            log.error("JPEG 编码失败", ex);
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "图片编码失败");
        } finally {
            writer.dispose();
        }
    }

    /**
     * 编码为 PNG。
     *
     * @param image 位图
     * @return PNG 字节
     */
    private byte[] encodePng(BufferedImage image) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", output)) {
                throw new ServiceException(ErrorCode.CONVERT_FAILED, "图片编码失败");
            }
            return output.toByteArray();
        } catch (IOException ex) {
            log.error("PNG 编码失败", ex);
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "图片编码失败");
        }
    }
}
