package com.boxtool.tool.pdf;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.common.util.FileTypeUtils;
import com.boxtool.framework.auth.UserContext;
import com.boxtool.tool.catalog.ToolCodes;
import com.boxtool.tool.image.ImageFormat;
import com.boxtool.tool.support.NamedBytes;
import com.boxtool.tool.support.PdfToolProperties;
import com.boxtool.tool.support.ResultDetail;
import com.boxtool.tool.support.ToolFileSupport;
import com.boxtool.tool.support.ToolResultVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * PDF 业务编排：合并、拆分与转图片。
 */
@Slf4j
@Component
public class PdfToolService {

    private static final String PDF_TYPE_HINT = "PDF";

    private static final String DEFAULT_SPLIT_NAME = "split";

    private static final String DEFAULT_RENDER_NAME = "page";

    private static final String DEFAULT_IMAGE_NAME = "pages";

    private final PdfTools pdfTools;

    private final ToolFileSupport toolFileSupport;

    private final PdfToolProperties properties;

    public PdfToolService(PdfTools pdfTools, ToolFileSupport toolFileSupport, PdfToolProperties properties) {
        this.pdfTools = pdfTools;
        this.toolFileSupport = toolFileSupport;
        this.properties = properties;
    }

    /**
     * 按顺序合并多个 PDF。
     *
     * @param files   上传的 PDF，顺序即合并顺序
     * @param options 合并参数，可为空
     * @param user    调用方上下文
     * @return 统一结果
     */
    public ToolResultVO merge(List<MultipartFile> files, PdfMergeOptions options, UserContext user) {
        PdfMergeOptions safeOptions = options == null ? new PdfMergeOptions() : options;
        validate(files);
        if (files.size() < 2) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "请至少选择 2 个 PDF 文件再合并");
        }
        toolFileSupport.ensureQuota(user, ToolCodes.PDF_MERGE);
        List<byte[]> contents = new ArrayList<>();
        for (MultipartFile file : files) {
            contents.add(readBytes(file));
        }
        MergedPdf merged = pdfTools.merge(contents, properties.getMaxPages());
        String fileName = FileTypeUtils.buildPdfFileName(safeOptions.getFileName(), "merged");
        List<ResultDetail> details = List.of(
                new ResultDetail("合并文件", files.size() + " 个"),
                new ResultDetail("输出页数", merged.pageCount() + " 页"));
        log.info("PDF 合并完成 owner:{}, files:{}, pages:{}", user.ownerKey(), files.size(), merged.pageCount());
        return toolFileSupport.finish(user, ToolCodes.PDF_MERGE, merged.content(), fileName,
                FileTypeUtils.PDF_CONTENT_TYPE, details);
    }

    /**
     * 拆分 PDF。
     *
     * @param files   上传的 PDF，仅支持单个文件
     * @param options 拆分参数，可为空
     * @param user    调用方上下文
     * @return 统一结果
     */
    public ToolResultVO split(List<MultipartFile> files, PdfSplitOptions options, UserContext user) {
        PdfSplitOptions safeOptions = options == null ? new PdfSplitOptions() : options;
        validate(files);
        MultipartFile file = singleFile(files);
        toolFileSupport.ensureQuota(user, ToolCodes.PDF_SPLIT);
        byte[] content = readBytes(file);
        int pages = pdfTools.pageCount(content);
        List<int[]> groups = resolveGroups(safeOptions, pages);
        List<NamedBytes> parts = pdfTools.split(content, groups, baseNameOf(file));
        List<ResultDetail> details = List.of(
                new ResultDetail("源文件页数", pages + " 页"),
                new ResultDetail("生成文件", parts.size() + " 个"),
                new ResultDetail("拆分模式", resolveModeName(safeOptions.getMode())));
        log.info("PDF 拆分完成 owner:{}, pages:{}, parts:{}", user.ownerKey(), pages, parts.size());
        return toolFileSupport.finishAsFileOrZip(user, ToolCodes.PDF_SPLIT, parts, safeOptions.getFileName(),
                DEFAULT_SPLIT_NAME, details);
    }

    /**
     * 将 PDF 每页渲染为图片。
     *
     * @param files   上传的 PDF，仅支持单个文件
     * @param options 渲染参数，可为空
     * @param user    调用方上下文
     * @return 统一结果
     */
    public ToolResultVO toImages(List<MultipartFile> files, PdfToImageOptions options, UserContext user) {
        PdfToImageOptions safeOptions = options == null ? new PdfToImageOptions() : options;
        validate(files);
        MultipartFile file = singleFile(files);
        int dpi = clamp(safeOptions.getDpi(), properties.getDpiMin(), properties.getDpiMax());
        ImageFormat format = safeOptions.getFormat() == ImageFormat.JPEG ? ImageFormat.JPEG : ImageFormat.PNG;
        toolFileSupport.ensureQuota(user, ToolCodes.PDF_TO_IMAGE);
        byte[] content = readBytes(file);
        int pages = pdfTools.pageCount(content);
        if (pages > properties.getMaxRenderPages()) {
            throw new ServiceException(ErrorCode.BAD_REQUEST,
                    "PDF 页数超出上限（最多渲染 " + properties.getMaxRenderPages() + " 页）");
        }
        List<NamedBytes> images = pdfTools.renderToImages(content, dpi, format);
        List<ResultDetail> details = List.of(
                new ResultDetail("渲染页数", images.size() + " 页"),
                new ResultDetail("渲染 DPI", String.valueOf(dpi)),
                new ResultDetail("输出格式", format.name()));
        log.info("PDF 转图片完成 owner:{}, pages:{}, dpi:{}", user.ownerKey(), images.size(), dpi);
        return toolFileSupport.finishAsFileOrZip(user, ToolCodes.PDF_TO_IMAGE,
                renameSingle(images, safeOptions.getFileName(), format), safeOptions.getFileName(),
                DEFAULT_IMAGE_NAME, details);
    }

    /**
     * 单页输出时允许用户自定义文件名。
     *
     * @param images     渲染结果
     * @param customName 自定义名称
     * @param format     图片格式
     * @return 处理后的产物
     */
    private List<NamedBytes> renameSingle(List<NamedBytes> images, String customName, ImageFormat format) {
        if (images.size() != 1 || !StringUtils.hasText(customName)) {
            return images;
        }
        NamedBytes single = images.get(0);
        String fileName = FileTypeUtils.buildFileName(customName, DEFAULT_RENDER_NAME, format.extension());
        return List.of(new NamedBytes(fileName, single.content()));
    }

    /**
     * 计算拆分分组。
     *
     * @param options 拆分参数
     * @param pages   文档总页数
     * @return 分组列表
     */
    private List<int[]> resolveGroups(PdfSplitOptions options, int pages) {
        if (options.getMode() == PdfSplitMode.RANGE) {
            return PageRangeParser.parse(options.getRanges(), pages);
        }
        List<int[]> groups = new ArrayList<>(pages);
        for (int pageNo = 1; pageNo <= pages; pageNo++) {
            groups.add(new int[]{pageNo, pageNo});
        }
        return groups;
    }

    /**
     * 拆分模式中文名称。
     *
     * @param mode 模式
     * @return 中文名
     */
    private String resolveModeName(PdfSplitMode mode) {
        return mode == PdfSplitMode.RANGE ? "按页码范围" : "每页一个文件";
    }

    /**
     * 校验上传的 PDF。
     *
     * @param files 上传文件
     */
    private void validate(List<MultipartFile> files) {
        toolFileSupport.validateFiles(files, FileTypeUtils.PDF_EXTENSIONS, properties.getMaxFiles(),
                properties.getMaxFileSizeMb(), PDF_TYPE_HINT);
    }

    /**
     * 取出唯一的上传文件。
     *
     * @param files 上传文件
     * @return 唯一文件
     */
    private MultipartFile singleFile(List<MultipartFile> files) {
        if (CollectionUtils.isEmpty(files) || files.size() != 1) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "该工具一次仅支持处理 1 个 PDF 文件");
        }
        return files.get(0);
    }

    /**
     * 取原始文件名作为输出前缀。
     *
     * @param file 上传文件
     * @return 前缀
     */
    private String baseNameOf(MultipartFile file) {
        String baseName = FileTypeUtils.stripExtension(file.getOriginalFilename());
        return StringUtils.hasText(baseName) ? baseName : "document";
    }

    /**
     * 读取文件字节。
     *
     * @param file 上传文件
     * @return 字节内容
     */
    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new ServiceException(ErrorCode.FILE_EMPTY, "读取上传文件失败：" + file.getOriginalFilename());
        }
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
}
