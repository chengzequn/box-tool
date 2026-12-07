package com.boxtool.tool.system;

/**
 * 策略操作类型。
 */
public enum BrowserPolicyAction {

    /**
     * 把扩展加入白名单
     */
    ALLOW("允许"),

    /**
     * 把扩展从白名单移除
     */
    REMOVE("移除");

    private final String displayName;

    BrowserPolicyAction(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
