package com.boxtool.tool.pdf;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.common.util.FileTypeUtils;
import com.boxtool.tool.image.ImageFormat;
import com.boxtool.tool.image.ImageProcessor;
import com.boxtool.tool.support.NamedBytes;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 基于 PDFBox 的 PDF 底层操作：合并、拆分与渲染为图片。
 */
@Slf4j
@Component
public class PdfTools {

    /**
     * 渲染图片的 JPEG 质量
     */
    private static final int JPEG_QUALITY = 90;

    private static final int PAGE_NO_WIDTH = 3;

    private final ImageProcessor imageProcessor;

    public PdfTools(ImageProcessor imageProcessor) {
        this.imageProcessor = imageProcessor;
    }

    /**
     * 读取 PDF 页数。
     *
     * @param content PDF 字节
     * @return 页数
     */
    public int pageCount(byte[] content) {
        try (PDDocument document = load(content)) {
            return document.getNumberOfPages();
        } catch (IOException ex) {
            log.error("读取 PDF 页数失败", ex);
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "PDF 读取失败，文件可能已损坏");
        }
    }

    /**
     * 按顺序合并多个 PDF。
     *
     * @param contents PDF 字节列表，顺序即页顺序
     * @param maxPages 合并后页数上限
     * @return 合并结果
     */
    public MergedPdf merge(List<byte[]> contents, int maxPages) {
        try (PDDocument target = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDFMergerUtility merger = new PDFMergerUtility();
            int totalPages = 0;
            for (byte[] content : contents) {
                try (PDDocument source = load(content)) {
                    totalPages += source.getNumberOfPages();
                    if (totalPages > maxPages) {
                        throw new ServiceException(ErrorCode.BAD_REQUEST,
                                "合并后页数超出上限（最多 " + maxPages + " 页）");
                    }
                    merger.appendDocument(target, source);
                }
            }
            target.save(output);
            return new MergedPdf(output.toByteArray(), target.getNumberOfPages());
        } catch (IOException ex) {
            log.error("PDF 合并失败", ex);
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "PDF 合并失败，请检查文件是否损坏");
        }
    }

    /**
     * 按页分组拆分 PDF。
     *
     * @param content  PDF 字节
     * @param groups   页分组，每段为 [起始页, 结束页]
     * @param baseName 输出文件名前缀
     * @return 拆分产物
     */
    public List<NamedBytes> split(byte[] content, List<int[]> groups, String baseName) {
        try (PDDocument source = load(content)) {
            List<NamedBytes> parts = new ArrayList<>();
            for (int[] group : groups) {
                parts.add(splitGroup(source, group, baseName));
            }
            return parts;
        } catch (IOException ex) {
            log.error("PDF 拆分失败", ex);
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "PDF 拆分失败，请检查文件是否损坏");
        }
    }

    /**
     * 将 PDF 每页渲染为图片。
     *
     * @param content PDF 字节
     * @param dpi     渲染 DPI
     * @param format  输出图片格式
     * @return 图片产物，按页顺序
     */
    public List<NamedBytes> renderToImages(byte[] content, int dpi, ImageFormat format) {
        try (PDDocument document = load(content)) {
            PDFRenderer renderer = new PDFRenderer(document);
            List<NamedBytes> images = new ArrayList<>();
            for (int index = 0; index < document.getNumberOfPages(); index++) {
                BufferedImage image = renderer.renderImageWithDPI(index, dpi, ImageType.RGB);
                byte[] encoded = imageProcessor.encode(image, format, JPEG_QUALITY);
                image.flush();
                images.add(new NamedBytes("page-" + padPageNo(index + 1) + "." + format.extension(), encoded));
            }
            return images;
        } catch (IOException ex) {
            log.error("PDF 渲染图片失败", ex);
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "PDF 渲染失败，请检查文件是否损坏");
        }
    }

    /**
     * 拆出单段页码范围。
     *
     * @param source   源文档
     * @param group    [起始页, 结束页]
     * @param baseName 输出文件名前缀
     * @return 拆分产物
     * @throws IOException 写入失败
     */
    private NamedBytes splitGroup(PDDocument source, int[] group, String baseName) throws IOException {
        try (PDDocument part = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (int pageNo = group[0]; pageNo <= group[1]; pageNo++) {
                int before = part.getNumberOfPages();
                PDPage imported = part.importPage(source.getPage(pageNo - 1));
                if (part.getNumberOfPages() == before) {
                    part.addPage(imported);
                }
            }
            part.save(output);
            return new NamedBytes(buildPartName(baseName, group), output.toByteArray());
        }
    }

    /**
     * 生成拆分后的文件名。
     *
     * @param baseName 前缀
     * @param group    [起始页, 结束页]
     * @return 文件名
     */
    private String buildPartName(String baseName, int[] group) {
        String suffix = group[0] == group[1]
                ? "-page-" + padPageNo(group[0])
                : "-pages-" + padPageNo(group[0]) + "-" + padPageNo(group[1]);
        return FileTypeUtils.buildFileName(baseName + suffix, "split", "pdf");
    }

    /**
     * 页码补零，便于排序。
     *
     * @param pageNo 页码
     * @return 补零后的页码
     */
    private String padPageNo(int pageNo) {
        return String.format(Locale.ROOT, "%0" + PAGE_NO_WIDTH + "d", pageNo);
    }

    /**
     * 加载 PDF，加密文件转换为业务异常。
     *
     * @param content PDF 字节
     * @return 文档对象，调用方负责关闭
     * @throws IOException 解析失败
     */
    private PDDocument load(byte[] content) throws IOException {
        try {
            return Loader.loadPDF(content);
        } catch (InvalidPasswordException ex) {
            throw new ServiceException(ErrorCode.PDF_ENCRYPTED);
        }
    }
}
