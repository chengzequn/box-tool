package com.boxtool.tool.system;

/**
 * 策略写入位置。
 *
 * <p>Policies 键默认只允许管理员写入，两种位置实际都需要 UAC 授权。</p>
 */
public enum PolicyScope {

    /**
     * 本机，对所有 Windows 账户生效
     */
    MACHINE("HKEY_LOCAL_MACHINE", "本机（所有用户）"),

    /**
     * 当前用户，仅对当前 Windows 账户生效
     */
    USER("HKEY_CURRENT_USER", "当前用户");

    private final String hivePath;

    private final String displayName;

    PolicyScope(String hivePath, String displayName) {
        this.hivePath = hivePath;
        this.displayName = displayName;
    }

    public String getHivePath() {
        return hivePath;
    }

    public String getDisplayName() {
        return displayName;
    }
}
