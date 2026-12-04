package com.boxtool.tool.net;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.tool.support.NetToolProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * 探测目标准入校验，避免工具箱被当作内网扫描或云元数据探测的跳板。
 *
 * <p>云元数据地址（169.254.0.0/16）始终拒绝；内网与本机地址由
 * {@code box.net.allow-private-target} 控制，本地开发默认放行，公网部署应关闭。</p>
 */
@Component
public class TargetGuard {

    private static final String METADATA_HOST = "169.254.169.254";

    private static final String METADATA_DOMAIN = "metadata.google.internal";

    private static final String LINK_LOCAL_PREFIX = "169.254.";

    private static final String HTTP_SCHEME = "http";

    private static final String HTTPS_SCHEME = "https";

    private final NetToolProperties properties;

    public TargetGuard(NetToolProperties properties) {
        this.properties = properties;
    }

    /**
     * 校验主机地址是否允许探测。
     *
     * @param host 主机（域名或 IP）
     * @return 规整后的主机名
     */
    public String checkHost(String host) {
        if (!StringUtils.hasText(host)) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "请填写目标主机");
        }
        String normalized = host.trim().toLowerCase(Locale.ROOT);
        if (isMetadataTarget(normalized)) {
            throw new ServiceException(ErrorCode.TARGET_NOT_ALLOWED, "云元数据地址不允许探测");
        }
        if (properties.isAllowPrivateTarget()) {
            return normalized;
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(normalized)) {
                if (isPrivateAddress(address)) {
                    throw new ServiceException(ErrorCode.TARGET_NOT_ALLOWED, "内网地址不允许探测：" + host);
                }
            }
        } catch (UnknownHostException ex) {
            throw new ServiceException(ErrorCode.NETWORK_ERROR, "无法解析目标主机：" + host);
        }
        return normalized;
    }

    /**
     * 校验 URL 是否允许探测。
     *
     * @param url 目标地址
     * @return 解析后的 URI
     */
    public URI checkUrl(String url) {
        if (!StringUtils.hasText(url)) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "请填写目标地址");
        }
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "目标地址格式不正确");
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(HTTP_SCHEME.equalsIgnoreCase(scheme) || HTTPS_SCHEME.equalsIgnoreCase(scheme))) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "仅支持 http/https 地址");
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "目标地址缺少主机名");
        }
        checkHost(uri.getHost());
        return uri;
    }

    /**
     * 是否为云元数据目标。
     *
     * @param host 规整后的主机
     * @return true 表示需要拒绝
     */
    private boolean isMetadataTarget(String host) {
        return METADATA_HOST.equals(host) || METADATA_DOMAIN.equals(host) || host.startsWith(LINK_LOCAL_PREFIX);
    }

    /**
     * 是否为内网/本机地址。
     *
     * @param address 解析后的地址
     * @return true 表示内网
     */
    private boolean isPrivateAddress(InetAddress address) {
        return address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress() || address.isMulticastAddress();
    }
}
