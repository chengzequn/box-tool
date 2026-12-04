package com.boxtool.tool.support;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 内存压缩包工具：多个产出文件统一打成 ZIP 供一次性下载。
 *
 * <p>只用于单次请求的产物打包，因此限制条目数与总字节数，避免内存被撑爆。</p>
 */
public final class ZipPacker {

    /**
     * 压缩包内最多条目数
     */
    private static final int MAX_ENTRIES = 500;

    /**
     * 压缩包解压后总字节上限（512MB）
     */
    private static final long MAX_TOTAL_BYTES = 512L * 1024 * 1024;

    private ZipPacker() {
    }

    /**
     * 将若干文件打包为 ZIP。
     *
     * @param entries 文件条目，名称重复时自动追加序号
     * @return ZIP 字节内容
     */
    public static byte[] pack(List<NamedBytes> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "没有可打包的输出文件");
        }
        if (entries.size() > MAX_ENTRIES) {
            throw new ServiceException(ErrorCode.FILE_COUNT_EXCEEDED, "输出文件数量超出上限");
        }
        long totalBytes = entries.stream().mapToLong(entry -> entry.content().length).sum();
        if (totalBytes > MAX_TOTAL_BYTES) {
            throw new ServiceException(ErrorCode.FILE_TOO_LARGE, "输出文件总体积超出上限");
        }
        Set<String> usedNames = new HashSet<>();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            for (NamedBytes entry : entries) {
                zip.putNextEntry(new ZipEntry(uniqueName(entry.name(), usedNames)));
                zip.write(entry.content());
                zip.closeEntry();
            }
            zip.finish();
            return output.toByteArray();
        } catch (IOException ex) {
            throw new ServiceException(ErrorCode.CONVERT_FAILED, "生成压缩包失败");
        }
    }

    /**
     * 处理压缩包内文件名冲突。
     *
     * @param name      原始名称
     * @param usedNames 已占用名称集合
     * @return 唯一名称
     */
    private static String uniqueName(String name, Set<String> usedNames) {
        String candidate = name;
        int dotIndex = name.lastIndexOf('.');
        String base = dotIndex > 0 ? name.substring(0, dotIndex) : name;
        String suffix = dotIndex > 0 ? name.substring(dotIndex) : "";
        int index = 2;
        while (!usedNames.add(candidate)) {
            candidate = base + "-" + index + suffix;
            index++;
        }
        return candidate;
    }
}
