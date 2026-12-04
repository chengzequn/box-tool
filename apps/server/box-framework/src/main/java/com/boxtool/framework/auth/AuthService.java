package com.boxtool.framework.auth;

/**
 * 认证扩展点。
 *
 * <p>当前仅提供 {@link AnonymousAuthService} 实现；后续接入芋道会员体系时，新增
 * {@code YudaoAuthService}（解析 Authorization 头并调用芋道 /member/auth/get-member）替换为默认实现即可，
 * 业务层依赖本接口不变。</p>
 */
public interface AuthService {

    /**
     * 设备指纹请求头，前端首次访问生成并持久化
     */
    String DEVICE_ID_HEADER = "X-Device-Id";

    /**
     * 获取当前调用方上下文。
     *
     * @return 调用方上下文，永不为 null
     */
    UserContext currentUser();
}
