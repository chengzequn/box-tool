package com.boxtool.tool.system;

import java.util.List;

/**
 * 单个浏览器的策略现状。
 *
 * @param browser   浏览器名称
 * @param hive      Hive 路径
 * @param keyPath   白名单完整键路径
 * @param allowlist 当前白名单
 * @param blocklist 当前阻止清单，包含 * 表示已阻止白名单以外的扩展
 */
public record BrowserPolicyStatusVO(String browser,
                                    String hive,
                                    String keyPath,
                                    List<String> allowlist,
                                    List<String> blocklist) {
}
