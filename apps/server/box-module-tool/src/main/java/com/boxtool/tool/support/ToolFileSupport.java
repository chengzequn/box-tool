package com.boxtool.tool.support;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.common.util.FileTypeUtils;
import com.boxtool.framework.auth.UserContext;
import com.boxtool.framework.file.FileStorageService;
import com.boxtool.framework.file.StoredFile;
import com.boxtool.framework.quota.QuotaService;
import com.boxtool.framework.quota.QuotaSnapshot;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Set;

/**
 * 工具通用流程支撑：入参文件校验、配额判定与产物落库。
 *
 * <p>各工具只在自身业务上做差异化处理，重复的「校验-扣配额-保存-组装返回值」统一下沉到这里。</p>
 */
@Slf4j
@Component
public class ToolFileSupport {

    private static final String DOWNLOAD_PATH_PREFIX = "/app-api/tool/download/";

    private static final long BYTES_PER_MB = 1024L * 1024L;

    private final FileStorageService fileStorageService;

    private final QuotaService quotaService;

    private final ObjectMapper objectMapper;

    public ToolFileSupport(FileStorageService fileStorageService, QuotaService quotaService,
                           ObjectMapper objectMapper) {
        this.fileStorageService = fileStorageService;
        this.quotaService = quotaService;
        this.objectMapper = objectMapper;
    }

    /**
     * 解析 multipart 中的 JSON 参数，非法 JSON 直接返回参数错误。
     *
     * @param options  JSON 字符串，允许为空
     * @param type     目标类型
     * @param fallback 为空时使用的默认值
     * @param <T>      参数类型
     * @return 参数对象
     */
    public <T> T parseOptions(String options, Class<T> type, T fallback) {
        if (options == null || options.isBlank()) {
            return fallback;
        }
        try {
            return objectMapper.readValue(options, type);
        } catch (JsonProcessingException ex) {
            log.warn("解析工具参数失败 options:{}", options);
            throw new ServiceException(ErrorCode.BAD_REQUEST, "转换参数格式不正确");
        }
    }

    /**
     * 校验上传文件数量、扩展名与体积。
     *
     * @param files             上传文件
     * @param allowedExtensions 允许的扩展名
     * @param maxFiles          单次最多文件数
     * @param maxFileSizeMb     单个文件最大体积（MB）
     * @param typeHint          类型提示，用于错误文案
     */
    public void validateFiles(List<MultipartFile> files, Set<String> allowedExtensions, int maxFiles,
                              int maxFileSizeMb, String typeHint) {
        if (CollectionUtils.isEmpty(files) || files.stream().allMatch(MultipartFile::isEmpty)) {
            throw new ServiceException(ErrorCode.FILE_EMPTY);
        }
        if (files.size() > maxFiles) {
            throw new ServiceException(ErrorCode.FILE_COUNT_EXCEEDED, "单次最多处理 " + maxFiles + " 个文件");
        }
        long maxFileSize = (long) maxFileSizeMb * BYTES_PER_MB;
        for (MultipartFile file : files) {
            if (file.isEmpty()) {
                throw new ServiceException(ErrorCode.FILE_EMPTY);
            }
            String fileName = file.getOriginalFilename();
            if (!allowedExtensions.contains(FileTypeUtils.extensionOf(fileName))) {
                throw new ServiceException(ErrorCode.FILE_TYPE_NOT_SUPPORTED,
                        "不支持的文件格式：" + fileName + "，仅支持 " + typeHint);
            }
            if (file.getSize() > maxFileSize) {
                throw new ServiceException(ErrorCode.FILE_TOO_LARGE,
                        "单个文件不能超过 " + maxFileSizeMb + "MB");
            }
        }
    }

    /**
     * 校验配额（不消耗），不足时抛出 QUOTA_EXCEEDED。
     *
     * @param user     调用方上下文
     * @param toolCode 工具编码
     * @return 当前配额快照
     */
    public QuotaSnapshot ensureQuota(UserContext user, String toolCode) {
        QuotaSnapshot snapshot = quotaService.snapshot(user, toolCode);
        if (snapshot.remain() <= 0) {
            throw new ServiceException(ErrorCode.QUOTA_EXCEEDED);
        }
        return snapshot;
    }

    /**
     * 消耗一次配额。
     *
     * @param user     调用方上下文
     * @param toolCode 工具编码
     * @return 扣减后的配额快照
     */
    public QuotaSnapshot consume(UserContext user, String toolCode) {
        return quotaService.tryConsume(user, toolCode);
    }

    /**
     * 保存产物并组装统一返回结果。
     *
     * @param user        调用方上下文
     * @param toolCode    工具编码
     * @param content     产物字节
     * @param fileName    安全文件名
     * @param contentType 内容类型
     * @param details     指标明细
     * @return 统一结果
     */
    public ToolResultVO finish(UserContext user, String toolCode, byte[] content, String fileName,
                               String contentType, List<ResultDetail> details) {
        QuotaSnapshot afterConsume = quotaService.tryConsume(user, toolCode);
        StoredFile storedFile = fileStorageService.save(content, fileName, contentType);
        return new ToolResultVO(storedFile.token(), storedFile.fileName(), storedFile.size(),
                DOWNLOAD_PATH_PREFIX + storedFile.token(), storedFile.expiresAt().toString(),
                afterConsume.remain(), details);
    }

    /**
     * 单份产物直接返回文件，多份产物打包为 ZIP。
     *
     * @param user        调用方上下文
     * @param toolCode    工具编码
     * @param produced    产物文件
     * @param customName  自定义输出名，为空时用兜底名
     * @param defaultName 兜底输出名（不含扩展名）
     * @param details     指标明细
     * @return 统一结果
     */
    public ToolResultVO finishAsFileOrZip(UserContext user, String toolCode, List<NamedBytes> produced,
                                          String customName, String defaultName, List<ResultDetail> details) {
        if (produced.size() == 1) {
            NamedBytes single = produced.get(0);
            return finish(user, toolCode, single.content(), single.name(),
                    FileTypeUtils.contentTypeOf(single.name()), details);
        }
        String zipName = FileTypeUtils.buildFileName(customName, defaultName, "zip");
        return finish(user, toolCode, ZipPacker.pack(produced), zipName, FileTypeUtils.ZIP_CONTENT_TYPE, details);
    }
}
