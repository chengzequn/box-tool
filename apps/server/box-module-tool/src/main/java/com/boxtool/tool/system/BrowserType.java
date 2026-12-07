package com.boxtool.tool.system;

import java.util.List;

/**
 * 目标浏览器。
 */
public enum BrowserType {

    /**
     * Google Chrome
     */
    CHROME("Chrome", "SOFTWARE\\Policies\\Google\\Chrome"),

    /**
     * Microsoft Edge
     */
    EDGE("Edge", "SOFTWARE\\Policies\\Microsoft\\Edge"),

    /**
     * Chrome 与 Edge 同时处理
     */
    BOTH("Chrome + Edge", null);

    private final String displayName;

    private final String policySubKey;

    BrowserType(String displayName, String policySubKey) {
        this.displayName = displayName;
        this.policySubKey = policySubKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * 组策略子键，BOTH 无对应子键。
     *
     * @return 相对 Hive 的策略键路径
     */
    public String getPolicySubKey() {
        return policySubKey;
    }

    /**
     * 展开为实际要处理的浏览器列表。
     *
     * @return 浏览器列表
     */
    public List<BrowserType> targets() {
        if (this == BOTH) {
            return List.of(CHROME, EDGE);
        }
        return List.of(this);
    }
}
