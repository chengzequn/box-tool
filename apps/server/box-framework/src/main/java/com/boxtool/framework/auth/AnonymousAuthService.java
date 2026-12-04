package com.boxtool.framework.auth;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 匿名身份实现：优先使用前端持久化的 {@code X-Device-Id}，缺失时按 IP + User-Agent 摘要兜底。
 *
 * <p>用于首期"纯游客可用"的配额计量；接入芋道会员后由新的 AuthService 实现接管。</p>
 */
@Slf4j
@Component
public class AnonymousAuthService implements AuthService {

    private static final String UNKNOWN_IP = "unknown-ip";

    private static final String FINGERPRINT_SEED = "box-tool-anonymous";

    private static final int DEVICE_ID_MAX_LENGTH = 64;

    private static final int FINGERPRINT_LENGTH = 32;

    @Override
    public UserContext currentUser() {
        HttpServletRequest request = currentRequest();
        String deviceId = request == null ? null : request.getHeader(DEVICE_ID_HEADER);
        if (deviceId == null || deviceId.isBlank()) {
            deviceId = buildFingerprint(request);
        }
        return UserContext.anonymous(sanitizeDeviceId(deviceId));
    }

    /**
     * 获取当前请求，非 Web 线程返回 null。
     *
     * @return 当前请求
     */
    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    /**
     * 基于 IP 与 User-Agent 生成兜底设备指纹，仅用于计量，不用于安全校验。
     *
     * @param request 当前请求，允许为空
     * @return 设备指纹
     */
    private String buildFingerprint(HttpServletRequest request) {
        if (request == null) {
            return digest(FINGERPRINT_SEED);
        }
        String ip = request.getRemoteAddr() == null ? UNKNOWN_IP : request.getRemoteAddr();
        String userAgent = request.getHeader("User-Agent") == null ? "" : request.getHeader("User-Agent");
        return digest(ip + "|" + userAgent);
    }

    /**
     * 过滤非法字符并限制长度，避免设备指纹被用于缓存键注入。
     *
     * @param deviceId 原始设备指纹
     * @return 清洗后的设备指纹
     */
    private String sanitizeDeviceId(String deviceId) {
        String cleaned = deviceId == null ? "" : deviceId.replaceAll("[^A-Za-z0-9_-]", "").trim();
        if (cleaned.isEmpty()) {
            cleaned = digest(FINGERPRINT_SEED);
        }
        return cleaned.length() > DEVICE_ID_MAX_LENGTH ? cleaned.substring(0, DEVICE_ID_MAX_LENGTH) : cleaned;
    }

    /**
     * 计算 SHA-256 摘要并截断。
     *
     * @param source 原始内容
     * @return 十六进制摘要
     */
    private String digest(String source) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String hex = HexFormat.of().formatHex(digest.digest(source.getBytes(StandardCharsets.UTF_8)));
            return hex.substring(0, FINGERPRINT_LENGTH);
        } catch (NoSuchAlgorithmException ex) {
            log.warn("计算设备指纹失败，使用随机值兜底", ex);
            return Long.toHexString(System.nanoTime());
        }
    }
}
