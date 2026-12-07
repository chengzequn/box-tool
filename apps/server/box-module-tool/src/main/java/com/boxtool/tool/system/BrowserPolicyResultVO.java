package com.boxtool.tool.system;

import java.util.List;

/**
 * 浏览器扩展信任策略处理结果。
 *
 * @param action   操作类型
 * @param scope    写入位置
 * @param entries  各浏览器的处理结果
 * @param elevated 是否通过 UAC 提权完成写入
 * @param message  结果说明
 */
public record BrowserPolicyResultVO(String action,
                                    String scope,
                                    List<BrowserPolicyEntryVO> entries,
                                    boolean elevated,
                                    String message) {
}
