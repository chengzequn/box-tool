package com.boxtool.tool.service;

import com.boxtool.common.exception.ServiceException;
import com.boxtool.framework.auth.UserContext;
import com.boxtool.framework.file.FileStorageService;
import com.boxtool.framework.file.StoredFile;
import com.boxtool.framework.file.StoredFileResource;
import com.boxtool.framework.quota.QuotaService;
import com.boxtool.framework.quota.QuotaSnapshot;
import com.boxtool.tool.dto.ImageToPdfResultVO;
import com.boxtool.tool.imagepdf.ImagePdfConverter;
import com.boxtool.tool.imagepdf.ImagePdfOptions;
import com.boxtool.tool.imagepdf.ImagePdfProperties;
import com.boxtool.tool.imagepdf.PdfPageSize;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 图片转 PDF 业务编排单元测试（不依赖 Spring 容器）。
 */
class ImageToPdfServiceTest {

    private static final float A4_WIDTH = 595.28f;

    private static final float A4_HEIGHT = 841.89f;

    private static final float DELTA = 0.5f;

    private final InMemoryStorage storage = new InMemoryStorage();

    private final ImagePdfProperties properties = new ImagePdfProperties();

    private final UserContext guest = UserContext.anonymous("test-device");

    @Test
    @DisplayName("多张不同比例的图片按 A4 生成对应页数与页面方向")
    void shouldConvertImagesToPdfWithExpectedPageSize() throws IOException {
        ImageToPdfService service = new ImageToPdfService(new ImagePdfConverter(), storage,
                new StubQuotaService(5), properties);
        List<MultipartFile> files = List.of(
                imageFile("landscape.png", 800, 600),
                imageFile("portrait.jpg", 600, 900),
                imageFile("square.png", 400, 400));

        ImageToPdfResultVO result = service.convert(files, new ImagePdfOptions(), guest);

        assertEquals(3, result.pageCount());
        assertEquals(4, result.remainQuota());
        assertTrue(result.downloadUrl().endsWith(result.taskId()));
        try (PDDocument document = Loader.loadPDF(storage.content(result.taskId()))) {
            assertEquals(3, document.getNumberOfPages());
            assertLandscape(document.getPage(0).getMediaBox());
            assertPortrait(document.getPage(1).getMediaBox());
            assertPortrait(document.getPage(2).getMediaBox());
        }
    }

    @Test
    @DisplayName("按图片原始尺寸生成页面时页面比例与图片一致")
    void shouldKeepImageAspectRatioForAutoPageSize() throws IOException {
        ImageToPdfService service = new ImageToPdfService(new ImagePdfConverter(), storage,
                new StubQuotaService(5), properties);
        ImagePdfOptions options = new ImagePdfOptions();
        options.setPageSize(PdfPageSize.AUTO);
        options.setMarginMm(0f);

        ImageToPdfResultVO result = service.convert(List.of(imageFile("wide.png", 960, 480)), options, guest);

        try (PDDocument document = Loader.loadPDF(storage.content(result.taskId()))) {
            PDRectangle box = document.getPage(0).getMediaBox();
            assertEquals(2.0f, box.getWidth() / box.getHeight(), 0.01f);
        }
    }

    @Test
    @DisplayName("配额用尽时拒绝转换")
    void shouldRejectWhenQuotaExceeded() throws IOException {
        ImageToPdfService service = new ImageToPdfService(new ImagePdfConverter(), storage,
                new StubQuotaService(0), properties);

        assertThrows(ServiceException.class,
                () -> service.convert(List.of(imageFile("a.png", 100, 100)), new ImagePdfOptions(), guest));
    }

    /**
     * 构造 PNG/JPEG 测试图片。
     *
     * @param fileName 文件名，用于推断格式
     * @param width    宽
     * @param height   高
     * @return 模拟上传文件
     */
    private MultipartFile imageFile(String fileName, int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.ORANGE);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        String format = fileName.endsWith(".jpg") ? "jpg" : "png";
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, format, output);
            String contentType = "jpg".equals(format) ? "image/jpeg" : "image/png";
            return new MockMultipartFile("files", fileName, contentType, output.toByteArray());
        }
    }

    private void assertLandscape(PDRectangle box) {
        assertEquals(A4_HEIGHT, box.getWidth(), DELTA);
        assertEquals(A4_WIDTH, box.getHeight(), DELTA);
    }

    private void assertPortrait(PDRectangle box) {
        assertEquals(A4_WIDTH, box.getWidth(), DELTA);
        assertEquals(A4_HEIGHT, box.getHeight(), DELTA);
    }

    /**
     * 内存文件存储桩。
     */
    private static class InMemoryStorage implements FileStorageService {

        private final Map<String, byte[]> contents = new HashMap<>();

        @Override
        public StoredFile save(byte[] content, String fileName, String contentType) {
            String token = "token-" + (contents.size() + 1);
            contents.put(token, content);
            return new StoredFile(token, fileName, contentType, content.length, Instant.now().plusSeconds(3600));
        }

        @Override
        public StoredFileResource load(String token) {
            throw new UnsupportedOperationException("测试桩不支持下载");
        }

        byte[] content(String token) {
            return contents.get(token);
        }
    }

    /**
     * 配额服务桩。
     */
    private static class StubQuotaService implements QuotaService {

        private final int limit;

        private int used;

        StubQuotaService(int limit) {
            this.limit = limit;
        }

        @Override
        public QuotaSnapshot snapshot(UserContext user, String toolCode) {
            return new QuotaSnapshot(limit, used, Math.max(limit - used, 0), LocalDateTime.now().plusDays(1));
        }

        @Override
        public QuotaSnapshot tryConsume(UserContext user, String toolCode) {
            used++;
            return snapshot(user, toolCode);
        }
    }
}
