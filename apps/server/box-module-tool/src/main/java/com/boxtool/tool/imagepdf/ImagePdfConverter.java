package com.boxtool.tool.imagepdf;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.common.util.FileTypeUtils;
import com.boxtool.tool.support.ImageExifSupport;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 基于 PDFBox 的图片转 PDF 转换器：一张图片对应一页，支持页尺寸、方向、边距与适应方式。
 *
 * <p>JPEG 且无 EXIF 旋转时直接无损嵌入原图，其余情况先解码为位图再嵌入。</p>
 */
@Slf4j
@Component
public class ImagePdfConverter {

    /**
     * 1 毫米对应的 PDF 点数
     */
    private static final float POINTS_PER_MM = 72f / 25.4f;

    /**
     * 屏幕基准 DPI，用于 "按图片尺寸" 的页面换算
     */
    private static final float SCREEN_DPI = 96f;

    private static final float POINTS_PER_PIXEL = 72f / SCREEN_DPI;

    private static final float MIN_CONTENT_SIZE = 1f;

    /**
     * 转换图片为 PDF。
     *
     * @param files   图片文件列表，顺序即页顺序
     * @param options 页面参数
     * @return PDF 内容与页数
     */
    public ConvertedPdf convert(List<MultipartFile> files, ImagePdfOptions options) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            for (MultipartFile file : files) {
                byte[] fileContent = file.getBytes();
                BufferedImage rawImage = decodeImage(file.getOriginalFilename(), fileContent);
                int orientation = ImageExifSupport.readOrientation(fileContent);
                BufferedImage image = ImageExifSupport.applyOrientation(rawImage, orientation);
                PDPage page = new PDPage(resolvePageBox(image, options));
                document.addPage(page);
                PDImageXObject imageXObject = createImageXObject(document, file.getOriginalFilename(),
                        fileContent, image, orientation == 1);
                try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                    drawImage(contentStream, imageXObject, page.getMediaBox(), options);
                }
                rawImage.flush();
                if (image != rawImage) {
                    image.flush();
                }
            }
            document.save(output);
            return new ConvertedPdf(output.toByteArray(), document.getNumberOfPages());
        } catch (ServiceException ex) {
            throw ex;
        } catch (IOException ex) {
            log.error("生成 PDF 失败", ex);
            throw new ServiceException(ErrorCode.CONVERT_FAILED, ex);
        }
    }

    /**
     * 解码图片，失败时说明文件被伪装或已损坏。
     *
     * @param fileName 原始文件名
     * @param content  文件字节
     * @return 位图
     */
    private BufferedImage decodeImage(String fileName, byte[] content) {
        try (InputStream inputStream = new ByteArrayInputStream(content)) {
            BufferedImage image = ImageIO.read(inputStream);
            if (image == null) {
                throw new ServiceException(ErrorCode.FILE_TYPE_NOT_SUPPORTED,
                        "文件无法解析为图片：" + fileName);
            }
            return image;
        } catch (IOException ex) {
            throw new ServiceException(ErrorCode.FILE_TYPE_NOT_SUPPORTED, "图片解析失败：" + fileName);
        }
    }

    /**
     * 创建 PDF 图片对象。
     *
     * @param document  PDF 文档
     * @param fileName  原始文件名
     * @param content   文件字节
     * @param image     位图
     * @param reuseJpeg 是否允许直接复用 JPEG 原始数据
     * @return PDF 图片对象
     * @throws IOException 图片编码失败
     */
    private PDImageXObject createImageXObject(PDDocument document, String fileName, byte[] content,
                                              BufferedImage image, boolean reuseJpeg) throws IOException {
        if (reuseJpeg && FileTypeUtils.isJpeg(fileName)) {
            try (InputStream inputStream = new ByteArrayInputStream(content)) {
                return JPEGFactory.createFromStream(document, inputStream);
            } catch (Exception ex) {
                log.warn("JPEG 原图直接嵌入失败，回退无损嵌入 file:{}", fileName, ex);
            }
        }
        return LosslessFactory.createFromImage(document, toDrawableImage(image));
    }

    /**
     * 将非常规图像类型统一转成 RGB，避免 PDFBox 不支持调色板/灰度等格式。
     *
     * @param image 原位图
     * @return 可嵌入的位图
     */
    private BufferedImage toDrawableImage(BufferedImage image) {
        int type = image.getType();
        if (type == BufferedImage.TYPE_INT_RGB || type == BufferedImage.TYPE_INT_ARGB
                || type == BufferedImage.TYPE_3BYTE_BGR) {
            return image;
        }
        BufferedImage converted = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = converted.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return converted;
    }

    /**
     * 计算页面尺寸（单位：点）。
     *
     * @param image   位图
     * @param options 页面参数
     * @return 页面区域
     */
    private PDRectangle resolvePageBox(BufferedImage image, ImagePdfOptions options) {
        float margin = marginPoints(options);
        float width;
        float height;
        if (options.getPageSize() == PdfPageSize.AUTO) {
            width = image.getWidth() * POINTS_PER_PIXEL + margin * 2;
            height = image.getHeight() * POINTS_PER_PIXEL + margin * 2;
            float maxEdge = Math.max(PdfPageSize.A4.getWidthMm(), PdfPageSize.A4.getHeightMm()) * POINTS_PER_MM;
            float scale = Math.min(1f, Math.min(maxEdge / width, maxEdge / height));
            width = width * scale;
            height = height * scale;
        } else {
            width = options.getPageSize().getWidthMm() * POINTS_PER_MM;
            height = options.getPageSize().getHeightMm() * POINTS_PER_MM;
        }
        float[] box = applyOrientation(width, height, image, options);
        return new PDRectangle(box[0], box[1]);
    }

    /**
     * 按请求方向调整页面宽高。
     *
     * @param width   页面原始宽（点）
     * @param height  页面原始高（点）
     * @param image   位图
     * @param options 页面参数
     * @return 调整后的 [宽, 高]
     */
    private float[] applyOrientation(float width, float height, BufferedImage image, ImagePdfOptions options) {
        boolean landscape = switch (options.getOrientation()) {
            case LANDSCAPE -> true;
            case PORTRAIT -> false;
            case AUTO -> image.getWidth() > image.getHeight();
        };
        boolean needSwap = (landscape && width < height) || (!landscape && width > height);
        return needSwap ? new float[]{height, width} : new float[]{width, height};
    }

    /**
     * 在页面内绘制图片，按适应方式等比缩放（COVER 会裁切超出内容区的部分）。
     *
     * @param contentStream 页面内容流
     * @param image         图片对象
     * @param pageBox       页面区域
     * @param options       页面参数
     * @throws IOException 写入失败
     */
    private void drawImage(PDPageContentStream contentStream, PDImageXObject image, PDRectangle pageBox,
                           ImagePdfOptions options) throws IOException {
        float margin = marginPoints(options);
        float marginX = Math.min(margin, pageBox.getWidth() / 4f);
        float marginY = Math.min(margin, pageBox.getHeight() / 4f);
        float contentWidth = Math.max(pageBox.getWidth() - marginX * 2, MIN_CONTENT_SIZE);
        float contentHeight = Math.max(pageBox.getHeight() - marginY * 2, MIN_CONTENT_SIZE);
        float imageWidth = image.getWidth();
        float imageHeight = image.getHeight();
        boolean cover = PdfImageFit.COVER == options.getFit();
        float scale = cover
                ? Math.max(contentWidth / imageWidth, contentHeight / imageHeight)
                : Math.min(contentWidth / imageWidth, contentHeight / imageHeight);
        float drawWidth = imageWidth * scale;
        float drawHeight = imageHeight * scale;
        float drawX = marginX + (contentWidth - drawWidth) / 2f;
        float drawY = marginY + (contentHeight - drawHeight) / 2f;

        contentStream.saveGraphicsState();
        if (cover) {
            contentStream.addRect(marginX, marginY, contentWidth, contentHeight);
            contentStream.clip();
        }
        contentStream.drawImage(image, drawX, drawY, drawWidth, drawHeight);
        contentStream.restoreGraphicsState();
    }

    /**
     * 页边距换算为点数。
     *
     * @param options 页面参数
     * @return 点数
     */
    private float marginPoints(ImagePdfOptions options) {
        return Math.max(options.getMarginMm(), 0f) * POINTS_PER_MM;
    }
}
