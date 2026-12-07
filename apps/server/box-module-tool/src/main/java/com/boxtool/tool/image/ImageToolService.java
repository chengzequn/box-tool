package com.boxtool.tool.image;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.common.util.FileTypeUtils;
import com.boxtool.framework.auth.UserContext;
import com.boxtool.tool.catalog.ToolCodes;
import com.boxtool.tool.support.ImageToolProperties;
import com.boxtool.tool.support.NamedBytes;
import com.boxtool.tool.support.ResultDetail;
import com.boxtool.tool.support.ToolFileSupport;
import com.boxtool.tool.support.ToolResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 图片处理业务编排：压缩、尺寸调整与加水印。
 *
 * <p>单文件直接输出图片，多文件统一打 ZIP；三者共用同一套校验与落库流程。</p>
 */
@Slf4j
@Component
public class ImageToolService {

    private static final String IMAGE_TYPE_HINT = "JPG/PNG/BMP/GIF";

    private static final double MIN_FONT_PERCENT = 1;

    private static final double MIN_SPACING = 0.5;

    private static final double MAX_SPACING = 8;

    private static final double MAX_ANGLE = 90;

    private static final int MAX_PADDING = 500;

    private static final String DEFAULT_COMPRESS_NAME = "images-compressed";

    private static final String DEFAULT_RESIZE_NAME = "images-resized";

    private static final String DEFAULT_WATERMARK_NAME = "images-watermarked";

    private final ImageProcessor imageProcessor;

    private final ToolFileSupport toolFileSupport;

    private final ImageToolProperties properties;

    public ImageToolService(ImageProcessor imageProcessor, ToolFileSupport toolFileSupport,
                            ImageToolProperties properties) {
        this.imageProcessor = imageProcessor;
        this.toolFileSupport = toolFileSupport;
        this.properties = properties;
    }

    /**
     * 压缩图片：通过重编码降低体积。
     *
     * @param files   上传图片
     * @param options 压缩参数，可为空
     * @param user    调用方上下文
     * @return 统一结果
     */
    public ToolResultVO compress(List<MultipartFile> files, ImageCompressOptions options, UserContext user) {
        ImageCompressOptions safeOptions = options == null ? new ImageCompressOptions() : options;
        int quality = clamp(safeOptions.getQuality(), properties.getQualityMin(), properties.getQualityMax());
        validate(files);
        toolFileSupport.ensureQuota(user, ToolCodes.IMAGE_COMPRESS);
        List<ProducedImage> produced = new ArrayList<>();
        long originalBytes = 0L;
        for (MultipartFile file : files) {
            byte[] content = readBytes(file);
            originalBytes += content.length;
            BufferedImage image = imageProcessor.decode(file.getOriginalFilename(), content);
            ImageFormat format = ImageFormat.resolve(safeOptions.getFormat(), file.getOriginalFilename());
            produced.add(new ProducedImage(buildName(file.getOriginalFilename(), safeOptions.getFileName(),
                    "compressed", format, produced.size()), imageProcessor.encode(image, format, quality)));
            image.flush();
        }
        long outputBytes = produced.stream().mapToLong(item -> item.content().length).sum();
        List<ResultDetail> details = List.of(
                new ResultDetail("处理图片", produced.size() + " 张"),
                new ResultDetail("原始体积", formatBytes(originalBytes)),
                new ResultDetail("输出体积", formatBytes(outputBytes)),
                new ResultDetail("压缩率", compressionRate(originalBytes, outputBytes)));
        log.info("图片压缩完成 owner:{}, files:{}, bytes:{}->{}", user.ownerKey(), files.size(),
                originalBytes, outputBytes);
        return deliver(user, ToolCodes.IMAGE_COMPRESS, produced, safeOptions.getFileName(),
                DEFAULT_COMPRESS_NAME, details);
    }

    /**
     * 调整图片尺寸。
     *
     * @param files   上传图片
     * @param options 尺寸参数，可为空
     * @param user    调用方上下文
     * @return 统一结果
     */
    public ToolResultVO resize(List<MultipartFile> files, ImageResizeOptions options, UserContext user) {
        ImageResizeOptions safeOptions = normalizeResize(options);
        validate(files);
        toolFileSupport.ensureQuota(user, ToolCodes.IMAGE_RESIZE);
        List<ProducedImage> produced = new ArrayList<>();
        StringBuilder sizeSummary = new StringBuilder();
        for (MultipartFile file : files) {
            byte[] content = readBytes(file);
            BufferedImage image = imageProcessor.decode(file.getOriginalFilename(), content);
            BufferedImage resized = imageProcessor.resize(image, safeOptions.getWidth(), safeOptions.getHeight(),
                    safeOptions.isKeepRatio(), safeOptions.isAllowUpscale());
            ImageFormat format = ImageFormat.resolve(safeOptions.getFormat(), file.getOriginalFilename());
            produced.add(new ProducedImage(buildName(file.getOriginalFilename(), safeOptions.getFileName(),
                    "resized", format, produced.size()), imageProcessor.encode(resized, format, 90)));
            appendSize(sizeSummary, resized.getWidth(), resized.getHeight());
            image.flush();
            if (resized != image) {
                resized.flush();
            }
        }
        List<ResultDetail> details = List.of(
                new ResultDetail("处理图片", produced.size() + " 张"),
                new ResultDetail("输出尺寸", sizeSummary.toString()));
        log.info("图片尺寸调整完成 owner:{}, files:{}, size:{}", user.ownerKey(), files.size(), sizeSummary);
        return deliver(user, ToolCodes.IMAGE_RESIZE, produced, safeOptions.getFileName(),
                DEFAULT_RESIZE_NAME, details);
    }

    /**
     * 为图片添加文字水印。
     *
     * @param files   上传图片
     * @param options 水印参数，可为空
     * @param user    调用方上下文
     * @return 统一结果
     */
    public ToolResultVO watermark(List<MultipartFile> files, ImageWatermarkOptions options, UserContext user) {
        ImageWatermarkOptions safeOptions = normalizeWatermark(options);
        validate(files);
        toolFileSupport.ensureQuota(user, ToolCodes.IMAGE_WATERMARK);
        List<ProducedImage> produced = new ArrayList<>();
        for (MultipartFile file : files) {
            byte[] content = readBytes(file);
            BufferedImage image = imageProcessor.decode(file.getOriginalFilename(), content);
            BufferedImage marked = imageProcessor.watermark(image, safeOptions);
            ImageFormat format = ImageFormat.resolve(safeOptions.getFormat(), file.getOriginalFilename());
            produced.add(new ProducedImage(buildName(file.getOriginalFilename(), safeOptions.getFileName(),
                    "watermarked", format, produced.size()), imageProcessor.encode(marked, format, 90)));
            image.flush();
            marked.flush();
        }
        List<ResultDetail> details = List.of(
                new ResultDetail("处理图片", produced.size() + " 张"),
                new ResultDetail("水印文字", safeOptions.getText()),
                new ResultDetail("排版方式", safeOptions.getMode() == WatermarkMode.TILE ? "平铺铺满" : "单条"));
        log.info("图片加水印完成 owner:{}, files:{}", user.ownerKey(), files.size());
        return deliver(user, ToolCodes.IMAGE_WATERMARK, produced, safeOptions.getFileName(),
                DEFAULT_WATERMARK_NAME, details);
    }

    /**
     * 统一校验上传图片数量、类型与体积。
     *
     * @param files 上传图片
     */
    private void validate(List<MultipartFile> files) {
        toolFileSupport.validateFiles(files, FileTypeUtils.IMAGE_EXTENSIONS, properties.getMaxFiles(),
                properties.getMaxFileSizeMb(), IMAGE_TYPE_HINT);
    }

    /**
     * 单文件直接返回图片，多文件打 ZIP。
     *
     * @param user        调用方上下文
     * @param toolCode    工具编码
     * @param produced    产出文件
     * @param customName  自定义输出名
     * @param defaultName 兜底输出名
     * @param details     指标明细
     * @return 统一结果
     */
    private ToolResultVO deliver(UserContext user, String toolCode, List<ProducedImage> produced,
                                 String customName, String defaultName, List<ResultDetail> details) {
        List<NamedBytes> entries = produced.stream()
                .map(item -> new NamedBytes(item.name(), item.content()))
                .toList();
        return toolFileSupport.finishAsFileOrZip(user, toolCode, entries, customName, defaultName, details);
    }

    /**
     * 生成输出文件名。
     *
     * @param originalName 原始文件名
     * @param customName   自定义名称
     * @param suffix       处理动作后缀
     * @param format       输出格式
     * @param index        同批次的序号
     * @return 输出文件名
     */
    private String buildName(String originalName, String customName, String suffix, ImageFormat format, int index) {
        String extension = format.extension();
        if (StringUtils.hasText(customName)) {
            String customBase = index == 0 ? customName : customName + "-" + (index + 1);
            return FileTypeUtils.buildFileName(customBase, suffix, extension);
        }
        String base = FileTypeUtils.stripExtension(originalName);
        if (!StringUtils.hasText(base)) {
            base = "image-" + (index + 1);
        }
        return FileTypeUtils.buildFileName(base + "-" + suffix, suffix, extension);
    }

    /**
     * 归一化尺寸参数。
     *
     * @param options 原始参数，可为空
     * @return 参数
     */
    private ImageResizeOptions normalizeResize(ImageResizeOptions options) {
        ImageResizeOptions safeOptions = options == null ? new ImageResizeOptions() : options;
        if (safeOptions.getWidth() <= 0 && safeOptions.getHeight() <= 0) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "请至少填写目标宽度或高度");
        }
        safeOptions.setWidth(clampDimension(safeOptions.getWidth()));
        safeOptions.setHeight(clampDimension(safeOptions.getHeight()));
        return safeOptions;
    }

    /**
     * 归一化水印参数。
     *
     * @param options 原始参数，可为空
     * @return 参数
     */
    private ImageWatermarkOptions normalizeWatermark(ImageWatermarkOptions options) {
        ImageWatermarkOptions safeOptions = options == null ? new ImageWatermarkOptions() : options;
        if (!StringUtils.hasText(safeOptions.getText())) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "请填写水印文字");
        }
        safeOptions.setText(safeOptions.getText().trim());
        if (safeOptions.getMode() == null) {
            safeOptions.setMode(WatermarkMode.TILE);
        }
        safeOptions.setFontSizePercent(clamp(safeOptions.getFontSizePercent(), MIN_FONT_PERCENT,
                properties.getMaxFontPercent()));
        safeOptions.setSpacing(clamp(safeOptions.getSpacing(), MIN_SPACING, MAX_SPACING));
        safeOptions.setAngle(clamp(safeOptions.getAngle(), 0, MAX_ANGLE));
        safeOptions.setOpacity(clamp(safeOptions.getOpacity(), properties.getMinOpacity(), properties.getMaxOpacity()));
        safeOptions.setPadding(clamp(safeOptions.getPadding(), 0, MAX_PADDING));
        if (safeOptions.getPosition() == null) {
            safeOptions.setPosition(WatermarkPosition.CENTER);
        }
        if (safeOptions.getFormat() == null) {
            safeOptions.setFormat(ImageFormat.AUTO);
        }
        return safeOptions;
    }

    /**
     * 限制边长在合法区间，0 表示自适应需保留。
     *
     * @param value 边长
     * @return 合法边长
     */
    private int clampDimension(int value) {
        if (value <= 0) {
            return 0;
        }
        return clamp(value, properties.getMinDimension(), properties.getMaxDimension());
    }

    /**
     * 读取文件字节，失败转换为业务异常。
     *
     * @param file 上传文件
     * @return 文件字节
     */
    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new ServiceException(ErrorCode.FILE_EMPTY, "读取上传文件失败：" + file.getOriginalFilename());
        }
    }

    /**
     * 拼接输出尺寸摘要。
     *
     * @param summary 摘要
     * @param width   宽
     * @param height  高
     */
    private void appendSize(StringBuilder summary, int width, int height) {
        if (summary.length() > 0) {
            summary.append("；");
        }
        summary.append(width).append('×').append(height);
    }

    /**
     * 计算压缩率描述。
     *
     * @param originalBytes 原始体积
     * @param outputBytes   输出体积
     * @return 描述文本
     */
    private String compressionRate(long originalBytes, long outputBytes) {
        if (originalBytes <= 0) {
            return "-";
        }
        double rate = (1 - outputBytes / (double) originalBytes) * 100;
        return String.format(Locale.ROOT, "%.1f%%", rate);
    }

    /**
     * 格式化字节数。
     *
     * @param bytes 字节数
     * @return 可读文本
     */
    private String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
        }
        if (bytes >= 1024L) {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        }
        return bytes + " B";
    }

    /**
     * 区间裁剪。
     *
     * @param value 原值
     * @param min   下限
     * @param max   上限
     * @return 裁剪后的值
     */
    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }

    /**
     * 区间裁剪（浮点数）。
     *
     * @param value 原值
     * @param min   下限
     * @param max   上限
     * @return 裁剪后的值
     */
    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(value, max));
    }

    /**
     * 处理后的图片。
     *
     * @param name    输出文件名
     * @param content 图片字节
     */
    private record ProducedImage(String name, byte[] content) {
    }
}
