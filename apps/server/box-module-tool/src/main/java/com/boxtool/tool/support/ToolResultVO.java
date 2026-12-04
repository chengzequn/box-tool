package com.boxtool.tool.support;

import java.util.List;

/**
 * 工具执行结果，产出文件的工具统一返回该结构。
 *
 * <p>{@code details} 承载各工具差异化的指标（页数、尺寸、压缩比等），前端泛化渲染，
 * 避免为每个工具单独定义 VO。</p>
 *
 * @param taskId      任务标识
 * @param fileName    输出文件名
 * @param size        输出体积（字节）
 * @param downloadUrl 下载地址
 * @param expiresAt   文件过期时间
 * @param remainQuota 剩余可用次数
 * @param details     指标明细
 */
public record ToolResultVO(String taskId,
                           String fileName,
                           long size,
                           String downloadUrl,
                           String expiresAt,
                           int remainQuota,
                           List<ResultDetail> details) {
}
