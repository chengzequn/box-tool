package com.boxtool.tool.service;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.common.util.FileTypeUtils;
import com.boxtool.framework.auth.UserContext;
import com.boxtool.framework.file.FileStorageService;
import com.boxtool.framework.file.StoredFile;
import com.boxtool.framework.quota.QuotaService;
import com.boxtool.framework.quota.QuotaSnapshot;
import com.boxtool.tool.catalog.ToolCodes;
import com.boxtool.tool.dto.ImageToPdfResultVO;
import com.boxtool.tool.imagepdf.ConvertedPdf;
import com.boxtool.tool.imagepdf.ImagePdfConverter;
import com.boxtool.tool.imagepdf.ImagePdfOptions;
import com.boxtool.tool.imagepdf.ImagePdfProperties;
import com.boxtool.tool.imagepdf.PdfImageFit;
import com.boxtool.tool.imagepdf.PdfOrientation;
import com.boxtool.tool.imagepdf.PdfPageSize;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 图片转 PDF 业务编排：参数校验、配额控制、转换与文件落库。
 */
@Slf4j
@Component
public class ImageToPdfService {

    private static final String DEFAULT_FILE_NAME = "images";

    private static final String DOWNLOAD_PATH_PREFIX = "/app-api/tool/download/";

    private static final long BYTES_PER_MB = 1024L * 1024L;

    private final ImagePdfConverter imagePdfConverter;

    private final FileStorageService fileStorageService;

    private final QuotaService quotaService;

    private final ImagePdfProperties imagePdfProperties;

    public ImageToPdfService(ImagePdfConverter imagePdfConverter,
                             FileStorageService fileStorageService,
                             QuotaService quotaService,
                             ImagePdfProperties imagePdfProperties) {
        this.imagePdfConverter = imagePdfConverter;
        this.fileStorageService = fileStorageService;
        this.quotaService = quotaService;
        this.imagePdfProperties = imagePdfProperties;
    }

    /**
     * 执行图片转 PDF。
     *
     * @param files   上传的图片，顺序即 PDF 页顺序
     * @param options 页面参数，可为空
     * @param user    调用方上下文
     * @return 转换结果（含下载地址与剩余次数）
     */
    public ImageToPdfResultVO convert(List<MultipartFile> files, ImagePdfOptions options, UserContext user) {
        ImagePdfOptions safeOptions = normalizeOptions(options);
        validateFiles(files);
        QuotaSnapshot snapshot = quotaService.snapshot(user, ToolCodes.IMAGE_TO_PDF);
        if (snapshot.remain() <= 0) {
            throw new ServiceException(ErrorCode.QUOTA_EXCEEDED);
        }
        ConvertedPdf convertedPdf = imagePdfConverter.convert(files, safeOptions);
        QuotaSnapshot afterConsume = quotaService.tryConsume(user, ToolCodes.IMAGE_TO_PDF);
        String fileName = FileTypeUtils.buildPdfFileName(safeOptions.getFileName(), DEFAULT_FILE_NAME);
        StoredFile storedFile = fileStorageService.save(convertedPdf.content(), fileName,
                FileTypeUtils.PDF_CONTENT_TYPE);
        log.info("图片转 PDF 完成 owner:{}, files:{}, pages:{}, size:{}", user.ownerKey(), files.size(),
                convertedPdf.pageCount(), storedFile.size());
        return new ImageToPdfResultVO(storedFile.token(), storedFile.fileName(), storedFile.size(),
                convertedPdf.pageCount(), DOWNLOAD_PATH_PREFIX + storedFile.token(),
                storedFile.expiresAt().toString(), afterConsume.remain());
    }

    /**
     * 校验上传文件数量、类型与大小。
     *
     * @param files 上传文件
     */
    private void validateFiles(List<MultipartFile> files) {
        if (CollectionUtils.isEmpty(files) || files.stream().allMatch(MultipartFile::isEmpty)) {
            throw new ServiceException(ErrorCode.FILE_EMPTY);
        }
        if (files.size() > imagePdfProperties.getMaxFiles()) {
            throw new ServiceException(ErrorCode.FILE_COUNT_EXCEEDED,
                    "单次最多转换 " + imagePdfProperties.getMaxFiles() + " 张图片");
        }
        long maxFileSize = (long) imagePdfProperties.getMaxFileSizeMb() * BYTES_PER_MB;
        for (MultipartFile file : files) {
            if (file.isEmpty()) {
                throw new ServiceException(ErrorCode.FILE_EMPTY);
            }
            if (!FileTypeUtils.isSupportedImage(file.getOriginalFilename())) {
                throw new ServiceException(ErrorCode.FILE_TYPE_NOT_SUPPORTED,
                        "不支持的图片格式：" + file.getOriginalFilename());
            }
            if (file.getSize() > maxFileSize) {
                throw new ServiceException(ErrorCode.FILE_TOO_LARGE,
                        "单张图片不能超过 " + imagePdfProperties.getMaxFileSizeMb() + "MB");
            }
        }
    }

    /**
     * 归一化参数：补齐默认值并裁剪越界项，避免非法入参进入转换器。
     *
     * @param options 原始参数，可为空
     * @return 可直接使用的参数
     */
    private ImagePdfOptions normalizeOptions(ImagePdfOptions options) {
        ImagePdfOptions safeOptions = options == null ? new ImagePdfOptions() : options;
        if (safeOptions.getPageSize() == null) {
            safeOptions.setPageSize(PdfPageSize.A4);
        }
        if (safeOptions.getOrientation() == null) {
            safeOptions.setOrientation(PdfOrientation.AUTO);
        }
        if (safeOptions.getFit() == null) {
            safeOptions.setFit(PdfImageFit.CONTAIN);
        }
        float margin = Math.max(0f, Math.min(safeOptions.getMarginMm(), imagePdfProperties.getMaxMarginMm()));
        safeOptions.setMarginMm(margin);
        return safeOptions;
    }
}
