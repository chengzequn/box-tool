package com.boxtool.framework.file;

/**
 * 文件存储扩展点。
 *
 * <p>首期使用本地磁盘实现（{@link LocalFileStorageService}），后续接入芋道 infra 文件服务
 * （FileApi）时新增实现类替换即可，工具业务无需改动。</p>
 */
public interface FileStorageService {

    /**
     * 保存文件，保留时长由配置决定。
     *
     * @param content     文件内容
     * @param fileName    安全文件名
     * @param contentType 内容类型
     * @return 文件元信息，含访问令牌
     */
    StoredFile save(byte[] content, String fileName, String contentType);

    /**
     * 读取文件，令牌不存在或已过期时抛出 FILE_EXPIRED 业务异常。
     *
     * @param token 访问令牌
     * @return 可下载的文件资源
     */
    StoredFileResource load(String token);
}
