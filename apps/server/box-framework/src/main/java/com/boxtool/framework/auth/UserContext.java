package com.boxtool.framework.auth;

/**
 * 当前调用方上下文。
 *
 * <p>匿名阶段由设备指纹生成 {@code userId}；接入芋道会员后由会员 id 填充，业务代码无需感知差异。</p>
 *
 * @param identityType 身份类型
 * @param userId       用户标识（匿名时等于设备指纹）
 * @param deviceId     设备指纹
 * @param memberLevel  会员等级，匿名用户为 GUEST
 */
public record UserContext(IdentityType identityType, String userId, String deviceId, String memberLevel) {

    /**
     * 构造匿名用户上下文。
     *
     * @param deviceId 设备指纹
     * @return 匿名用户上下文
     */
    public static UserContext anonymous(String deviceId) {
        return new UserContext(IdentityType.ANONYMOUS, "guest-" + deviceId, deviceId, "GUEST");
    }

    /**
     * 是否为会员。
     *
     * @return true 表示会员
     */
    public boolean isMember() {
        return IdentityType.MEMBER == identityType;
    }

    /**
     * 配额统计维度键，用于隔离不同身份的计数。
     *
     * @return 身份键
     */
    public String ownerKey() {
        return identityType.name() + ":" + userId;
    }
}
