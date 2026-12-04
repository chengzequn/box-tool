package com.boxtool.tool.net;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.framework.auth.UserContext;
import com.boxtool.tool.catalog.ToolCodes;
import com.boxtool.tool.support.NetToolProperties;
import com.boxtool.tool.support.ToolFileSupport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * 网络探测业务编排：端口连通性、DNS 解析与 HTTP 探测。
 *
 * <p>全部基于 JDK 自带能力（Socket / JNDI DNS / java.net.http），不引入第三方库。</p>
 */
@Slf4j
@Component
public class NetworkToolService {

    private static final String DNS_CONTEXT_FACTORY = "com.sun.jndi.dns.DnsContextFactory";

    private static final String USER_AGENT = "BoxTool/1.0 (+http-probe)";

    private static final int HTTP_TIMEOUT_SECONDS = 10;

    /**
     * JNDI DNS 单次查询超时（毫秒）
     */
    private static final String DNS_TIMEOUT_MS = "3000";

    private static final int DNS_RETRIES = 2;

    private static final int MIN_TIMEOUT_MS = 200;

    private static final int MAX_TIMEOUT_MS = 10000;

    private final NetToolProperties properties;

    private final ToolFileSupport toolFileSupport;

    private final TargetGuard targetGuard;

    private final HttpClient httpClient;

    public NetworkToolService(NetToolProperties properties, ToolFileSupport toolFileSupport,
                              TargetGuard targetGuard) {
        this.properties = properties;
        this.toolFileSupport = toolFileSupport;
        this.targetGuard = targetGuard;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * 检测端口连通性。
     *
     * @param request 检测请求
     * @param user    调用方上下文
     * @return 检测结果
     */
    public PortCheckVO checkPorts(PortCheckRequest request, UserContext user) {
        String host = targetGuard.checkHost(request.getHost());
        List<Integer> ports = new ArrayList<>(new LinkedHashSet<>(request.getPorts()));
        if (ports.size() > properties.getMaxPorts()) {
            throw new ServiceException(ErrorCode.BAD_REQUEST,
                    "单次最多检测 " + properties.getMaxPorts() + " 个端口");
        }
        int timeoutMs = clamp(request.getTimeoutMs() == null ? properties.getConnectTimeoutMs()
                : request.getTimeoutMs(), MIN_TIMEOUT_MS, MAX_TIMEOUT_MS);
        toolFileSupport.consume(user, ToolCodes.PORT_CHECK);
        long start = System.currentTimeMillis();
        List<PortResultItem> results = new ArrayList<>(ports.size());
        for (Integer port : ports) {
            results.add(probePort(host, port, timeoutMs));
        }
        long elapsedMs = System.currentTimeMillis() - start;
        log.info("端口检测完成 owner:{}, host:{}, ports:{}, elapsed:{}", user.ownerKey(), host, ports.size(),
                elapsedMs);
        return new PortCheckVO(host, elapsedMs, results);
    }

    /**
     * 查询 DNS 记录。
     *
     * @param request 查询请求
     * @param user    调用方上下文
     * @return 查询结果
     */
    public DnsLookupVO lookupDns(DnsLookupRequest request, UserContext user) {
        String domain = normalizeDomain(request.getDomain());
        targetGuard.checkHost(domain);
        DnsRecordType recordType = request.getRecordType() == null ? DnsRecordType.A : request.getRecordType();
        toolFileSupport.consume(user, ToolCodes.DNS_LOOKUP);
        long start = System.currentTimeMillis();
        List<String> records = resolveRecords(domain, recordType);
        long elapsedMs = System.currentTimeMillis() - start;
        log.info("DNS 查询完成 owner:{}, domain:{}, type:{}, records:{}", user.ownerKey(), domain, recordType,
                records.size());
        return new DnsLookupVO(domain, recordType.name(), records, elapsedMs);
    }

    /**
     * 探测 HTTP 状态码、重定向链路与响应头。
     *
     * @param request 探测请求
     * @param user    调用方上下文
     * @return 探测结果
     */
    public HttpProbeVO probeHttp(HttpProbeRequest request, UserContext user) {
        URI target = targetGuard.checkUrl(request.getUrl());
        ProbeMethod method = request.getMethod() == null ? ProbeMethod.GET : request.getMethod();
        toolFileSupport.consume(user, ToolCodes.HTTP_PROBE);
        long start = System.currentTimeMillis();
        List<RedirectHop> redirects = new ArrayList<>();
        HttpResponse<Void> response = send(target, method);
        URI current = target;
        int hop = 0;
        while (request.isFollowRedirects() && isRedirect(response.statusCode())
                && hop < properties.getMaxRedirects()) {
            String location = response.headers().firstValue("Location").orElse(null);
            if (location == null) {
                break;
            }
            redirects.add(new RedirectHop(response.statusCode(), current.toString(), location));
            current = resolveLocation(current, location);
            targetGuard.checkUrl(current.toString());
            response = send(current, method);
            hop++;
        }
        long elapsedMs = System.currentTimeMillis() - start;
        HttpHeaders headers = response.headers();
        String contentType = headers.firstValue("content-type").orElse("");
        long contentLength = headers.firstValueAsLong("content-length").orElse(-1L);
        log.info("HTTP 探测完成 owner:{}, url:{}, status:{}, redirects:{}", user.ownerKey(), target,
                response.statusCode(), redirects.size());
        return new HttpProbeVO(response.statusCode(), current.toString(), elapsedMs, redirects,
                headers.map(), contentType, contentLength);
    }

    /**
     * 单端口探测。
     *
     * @param host      目标主机
     * @param port      端口
     * @param timeoutMs 连接超时
     * @return 探测结果
     */
    private PortResultItem probePort(String host, int port, int timeoutMs) {
        long start = System.currentTimeMillis();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            return new PortResultItem(port, true, System.currentTimeMillis() - start, "端口开放");
        } catch (SocketTimeoutException ex) {
            return new PortResultItem(port, false, System.currentTimeMillis() - start, "连接超时");
        } catch (IOException ex) {
            return new PortResultItem(port, false, System.currentTimeMillis() - start, "连接失败或被拒绝");
        }
    }

    /**
     * 通过 JNDI DNS 查询记录。
     *
     * @param domain     域名
     * @param recordType 记录类型
     * @return 记录列表
     */
    private List<String> resolveRecords(String domain, DnsRecordType recordType) {
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, DNS_CONTEXT_FACTORY);
        env.put("com.sun.jndi.dns.timeout.initial", DNS_TIMEOUT_MS);
        env.put("com.sun.jndi.dns.timeout.retries", String.valueOf(DNS_RETRIES));
        DirContext context = null;
        try {
            context = new InitialDirContext(env);
            Attribute attribute = context.getAttributes(domain, new String[]{recordType.name()})
                    .get(recordType.name());
            List<String> records = new ArrayList<>();
            if (attribute == null) {
                return records;
            }
            NamingEnumeration<?> values = attribute.getAll();
            while (values.hasMore()) {
                records.add(String.valueOf(values.next()));
            }
            return records;
        } catch (NamingException ex) {
            log.warn("DNS 查询失败 domain:{}, type:{}", domain, recordType, ex);
            throw new ServiceException(ErrorCode.NETWORK_ERROR, "未查询到 " + recordType + " 记录，请确认域名是否存在");
        } finally {
            closeQuietly(context);
        }
    }

    /**
     * 发送一次 HTTP 请求（不跟随重定向）。
     *
     * @param uri    目标地址
     * @param method 请求方法
     * @return 响应
     */
    private HttpResponse<Void> send(URI uri, ProbeMethod method) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(HTTP_TIMEOUT_SECONDS))
                .method(method.name(), HttpRequest.BodyPublishers.noBody())
                .header("User-Agent", USER_AGENT)
                .build();
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (IOException ex) {
            log.warn("HTTP 探测请求失败 url:{}", uri, ex);
            throw new ServiceException(ErrorCode.NETWORK_ERROR, "请求失败：" + describe(ex));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceException(ErrorCode.NETWORK_ERROR, "请求被中断");
        }
    }

    /**
     * 解析重定向目标地址。
     *
     * @param current  当前地址
     * @param location Location 响应头
     * @return 目标地址
     */
    private URI resolveLocation(URI current, String location) {
        try {
            return current.resolve(location.trim());
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(ErrorCode.NETWORK_ERROR, "重定向地址不合法：" + location);
        }
    }

    /**
     * 是否重定向状态码。
     *
     * @param status 状态码
     * @return true 表示重定向
     */
    private boolean isRedirect(int status) {
        return status == HttpURLConnection.HTTP_MOVED_PERM || status == HttpURLConnection.HTTP_MOVED_TEMP
                || status == HttpURLConnection.HTTP_SEE_OTHER || status == 307 || status == 308;
    }

    /**
     * 规整域名：去空格、去末尾点号、转小写。
     *
     * @param domain 原始域名
     * @return 规整后的域名
     */
    private String normalizeDomain(String domain) {
        String normalized = domain == null ? "" : domain.trim().toLowerCase(Locale.ROOT);
        while (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    /**
     * 关闭上下文。
     *
     * @param context 目录上下文
     */
    private void closeQuietly(DirContext context) {
        if (context == null) {
            return;
        }
        try {
            context.close();
        } catch (NamingException ex) {
            log.debug("关闭 DNS 上下文失败", ex);
        }
    }

    /**
     * 提取异常描述，用于前端提示。
     *
     * @param ex 异常
     * @return 描述文本
     */
    private String describe(IOException ex) {
        String message = ex.getMessage();
        return message == null || message.isBlank() ? "网络不可达" : message;
    }

    /**
     * 区间裁剪。
     *
     * @param value 原值
     * @param min   下限
     * @param max   上限
     * @return 裁剪后的值
     */
    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(value, max));
    }
}
