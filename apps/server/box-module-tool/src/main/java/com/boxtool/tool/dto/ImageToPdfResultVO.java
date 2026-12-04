package com.boxtool.tool.dto;

/**
 * 图片转 PDF 结果。
 *
 * @param taskId      任务标识（下载令牌）
 * @param fileName    生成的文件名
 * @param size        文件字节数
 * @param pageCount   页数
 * @param downloadUrl 下载地址（相对服务端根路径）
 * @param expiresAt   文件过期时间
 * @param remainQuota 本次转换后剩余可用次数
 */
public record ImageToPdfResultVO(String taskId,
                                 String fileName,
                                 long size,
                                 int pageCount,
                                 String downloadUrl,
                                 String expiresAt,
                                 int remainQuota) {
}
