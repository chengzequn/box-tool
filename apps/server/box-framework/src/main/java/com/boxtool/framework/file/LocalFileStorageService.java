package com.boxtool.framework.file;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.common.util.FileTypeUtils;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地磁盘文件存储实现：文件落在临时目录，元信息保存在进程内，按 TTL 定时清理。
 *
 * <p>重启后未下载的文件会失效，符合首期"临时转换产物"的定位。</p>
 */
@Slf4j
@Component
public class LocalFileStorageService implements FileStorageService {

    private final StorageProperties storageProperties;

    private final Map<String, LocalFileEntry> entries = new ConcurrentHashMap<>();

    private Path rootDir;

    public LocalFileStorageService(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    /**
     * 初始化临时目录。
     */
    @PostConstruct
    public void init() {
        try {
            this.rootDir = Paths.get(storageProperties.getTmpDir()).toAbsolutePath().normalize();
            Files.createDirectories(this.rootDir);
            log.info("临时文件目录初始化完成: {}", this.rootDir);
        } catch (IOException ex) {
            throw new IllegalStateException("初始化临时文件目录失败: " + storageProperties.getTmpDir(), ex);
        }
    }

    @Override
    public StoredFile save(byte[] content, String fileName, String contentType) {
        if (content == null || content.length == 0) {
            throw new ServiceException(ErrorCode.FILE_EMPTY);
        }
        String token = UUID.randomUUID().toString().replace("-", "");
        String extension = FileTypeUtils.extensionOf(fileName);
        Path target = rootDir.resolve(extension.isEmpty() ? token : token + "." + extension);
        try {
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException ex) {
            log.error("写入临时文件失败 path:{}", target, ex);
            throw new ServiceException(ErrorCode.INTERNAL_ERROR, "保存文件失败，请稍后重试");
        }
        Instant expiresAt = Instant.now().plus(Duration.ofMinutes(storageProperties.getTtlMinutes()));
        entries.put(token, new LocalFileEntry(target, fileName, contentType, content.length, expiresAt));
        return new StoredFile(token, fileName, contentType, content.length, expiresAt);
    }

    @Override
    public StoredFileResource load(String token) {
        LocalFileEntry entry = token == null ? null : entries.get(token);
        if (entry == null) {
            throw new ServiceException(ErrorCode.FILE_EXPIRED);
        }
        if (entry.expiresAt().isBefore(Instant.now()) || !Files.exists(entry.path())) {
            entries.remove(token, entry);
            deleteQuietly(entry.path());
            throw new ServiceException(ErrorCode.FILE_EXPIRED);
        }
        return new StoredFileResource(entry.path(), entry.fileName(), entry.contentType(), entry.size());
    }

    /**
     * 定时清理过期文件，默认每小时执行一次。
     */
    @Scheduled(cron = "${box.storage.cleanup-cron:0 0 * * * *}")
    public void cleanExpiredFiles() {
        Instant now = Instant.now();
        int removed = 0;
        for (Map.Entry<String, LocalFileEntry> item : entries.entrySet()) {
            LocalFileEntry entry = item.getValue();
            if (entry.expiresAt().isBefore(now) && entries.remove(item.getKey(), entry)) {
                deleteQuietly(entry.path());
                removed++;
            }
        }
        if (removed > 0) {
            log.info("清理过期临时文件数:{}", removed);
        }
    }

    /**
     * 删除文件并忽略异常。
     *
     * @param path 文件路径
     */
    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("删除临时文件失败 path:{}", path, ex);
        }
    }

    /**
     * 进程内文件索引。
     *
     * @param path        实际路径
     * @param fileName    下载文件名
     * @param contentType 内容类型
     * @param size        字节数
     * @param expiresAt   过期时间
     */
    private record LocalFileEntry(Path path, String fileName, String contentType, long size, Instant expiresAt) {
    }
}
