package com.boxtool.framework.file;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 文件存储配置，对应 application.yml 中的 {@code box.storage.*}。
 */
@Data
@ConfigurationProperties(prefix = "box.storage")
public class StorageProperties {

    /**
     * 临时文件目录
     */
    private String tmpDir = "./data/tmp";

    /**
     * 文件保留时长（分钟）
     */
    private long ttlMinutes = 120L;
}
