package com.boxtool.tool.controller;

import com.boxtool.common.api.CommonResult;
import com.boxtool.framework.auth.AuthService;
import com.boxtool.tool.net.DnsLookupRequest;
import com.boxtool.tool.net.DnsLookupVO;
import com.boxtool.tool.net.HttpProbeRequest;
import com.boxtool.tool.net.HttpProbeVO;
import com.boxtool.tool.net.NetworkToolService;
import com.boxtool.tool.net.PortCheckRequest;
import com.boxtool.tool.net.PortCheckVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 网络维护接口：端口检测、DNS 查询与 HTTP 探测。
 *
 * <p>均由服务端发起探测；桌面端可在本地完成端口与 A/AAAA 查询后不再调用本接口。</p>
 */
@RestController
@RequestMapping("/app-api/tool")
public class NetworkToolController {

    private final NetworkToolService networkToolService;

    private final AuthService authService;

    public NetworkToolController(NetworkToolService networkToolService, AuthService authService) {
        this.networkToolService = networkToolService;
        this.authService = authService;
    }

    /**
     * 检测端口连通性。
     *
     * @param request 请求体，例如 {"host":"example.com","ports":[80,443],"timeoutMs":3000}
     * @return 各端口检测结果
     */
    @PostMapping("/port-check")
    public CommonResult<PortCheckVO> portCheck(@Valid @RequestBody PortCheckRequest request) {
        return CommonResult.success(networkToolService.checkPorts(request, authService.currentUser()));
    }

    /**
     * 查询 DNS 记录。
     *
     * @param request 请求体，例如 {"domain":"example.com","recordType":"A"}
     * @return 解析记录
     */
    @PostMapping("/dns-lookup")
    public CommonResult<DnsLookupVO> dnsLookup(@Valid @RequestBody DnsLookupRequest request) {
        return CommonResult.success(networkToolService.lookupDns(request, authService.currentUser()));
    }

    /**
     * 探测 HTTP 状态码、重定向链路与响应头。
     *
     * @param request 请求体，例如 {"url":"https://example.com","method":"HEAD"}
     * @return 探测结果
     */
    @PostMapping("/http-probe")
    public CommonResult<HttpProbeVO> httpProbe(@Valid @RequestBody HttpProbeRequest request) {
        return CommonResult.success(networkToolService.probeHttp(request, authService.currentUser()));
    }
}
