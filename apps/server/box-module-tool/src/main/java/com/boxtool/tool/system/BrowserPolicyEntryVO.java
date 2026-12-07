package com.boxtool.tool.system;

import java.util.List;

/**
 * 单个浏览器的策略处理结果。
 *
 * @param browser       浏览器名称
 * @param hive          Hive 路径
 * @param keyPath       白名单完整键路径
 * @param allowlist     写入后的白名单
 * @param added         本次新增的扩展 ID
 * @param removed       本次移除的扩展 ID
 * @param blockedOthers 是否已阻止白名单以外的扩展
 */
public record BrowserPolicyEntryVO(String browser,
                                   String hive,
                                   String keyPath,
                                   List<String> allowlist,
                                   List<String> added,
                                   List<String> removed,
                                   boolean blockedOthers) {
}
