package com.boxtool.common.util;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件类型与文件名工具。
 */
public final class FileTypeUtils {

    /**
     * PDF 内容类型
     */
    public static final String PDF_CONTENT_TYPE = "application/pdf";

    /**
     * ZIP 内容类型
     */
    public static final String ZIP_CONTENT_TYPE = "application/zip";

    /**
     * PNG 内容类型
     */
    public static final String PNG_CONTENT_TYPE = "image/png";

    /**
     * JPEG 内容类型
     */
    public static final String JPEG_CONTENT_TYPE = "image/jpeg";

    /**
     * 支持的图片扩展名（JDK ImageIO 原生支持，不含 WebP）
     */
    public static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "bmp", "gif");

    /**
     * 支持的 PDF 扩展名
     */
    public static final Set<String> PDF_EXTENSIONS = Set.of("pdf");

    private static final String PDF_EXTENSION = "pdf";

    private static final Set<String> JPEG_EXTENSIONS = Set.of("jpg", "jpeg");

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "pdf", PDF_CONTENT_TYPE,
            "zip", ZIP_CONTENT_TYPE,
            "png", PNG_CONTENT_TYPE,
            "jpg", JPEG_CONTENT_TYPE,
            "jpeg", JPEG_CONTENT_TYPE,
            "bmp", "image/bmp",
            "gif", "image/gif");

    private static final int MAX_FILE_NAME_LENGTH = 80;

    private FileTypeUtils() {
    }

    /**
     * 获取小写扩展名。
     *
     * @param fileName 文件名
     * @return 扩展名，无扩展名时返回空字符串
     */
    public static String extensionOf(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 判断是否为当前支持的图片类型。
     *
     * @param fileName 文件名
     * @return true 表示支持
     */
    public static boolean isSupportedImage(String fileName) {
        return IMAGE_EXTENSIONS.contains(extensionOf(fileName));
    }

    /**
     * 判断是否为 PDF 文件。
     *
     * @param fileName 文件名
     * @return true 表示 PDF
     */
    public static boolean isPdf(String fileName) {
        return PDF_EXTENSIONS.contains(extensionOf(fileName));
    }

    /**
     * 判断是否为 JPEG 图片（JPEG 可无损嵌入 PDF，无需重编码）。
     *
     * @param fileName 文件名
     * @return true 表示 JPEG
     */
    public static boolean isJpeg(String fileName) {
        return JPEG_EXTENSIONS.contains(extensionOf(fileName));
    }

    /**
     * 去除扩展名。
     *
     * @param fileName 文件名
     * @return 不含扩展名的文件名
     */
    public static String stripExtension(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "";
        }
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
    }

    /**
     * 按扩展名推断内容类型，未知类型回落为二进制流。
     *
     * @param fileName 文件名
     * @return 内容类型
     */
    public static String contentTypeOf(String fileName) {
        return CONTENT_TYPES.getOrDefault(extensionOf(fileName), DEFAULT_CONTENT_TYPE);
    }

    /**
     * 生成安全的 PDF 文件名。
     *
     * @param rawName     用户提供的文件名，允许为空
     * @param defaultName 兜底文件名（不含扩展名）
     * @return 安全文件名，必定以 .pdf 结尾
     */
    public static String buildPdfFileName(String rawName, String defaultName) {
        return buildFileName(rawName, defaultName, PDF_EXTENSION);
    }

    /**
     * 生成安全的下载文件名：过滤路径分隔符与控制字符、截断超长名称并补齐扩展名。
     *
     * @param rawName     用户提供的文件名，允许为空
     * @param defaultName 兜底文件名（不含扩展名）
     * @param extension   目标扩展名，不含点号
     * @return 安全文件名
     */
    public static String buildFileName(String rawName, String defaultName, String extension) {
        String suffix = (extension == null || extension.isBlank())
                ? "" : "." + extension.toLowerCase(Locale.ROOT);
        String candidate = (rawName == null || rawName.isBlank()) ? defaultName : rawName;
        if (candidate == null || candidate.isBlank()) {
            candidate = "download";
        }
        String cleaned = candidate.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_").trim();
        if (cleaned.isEmpty()) {
            cleaned = "download";
        }
        boolean hasExtension = !suffix.isEmpty() && cleaned.toLowerCase(Locale.ROOT).endsWith(suffix);
        String baseName = hasExtension ? cleaned.substring(0, cleaned.length() - suffix.length()) : cleaned;
        if (baseName.length() > MAX_FILE_NAME_LENGTH) {
            baseName = baseName.substring(0, MAX_FILE_NAME_LENGTH);
        }
        return baseName + suffix;
    }
}
