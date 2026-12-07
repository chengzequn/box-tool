package com.boxtool.tool.controller;

import com.boxtool.common.api.CommonResult;
import com.boxtool.tool.system.BrowserExtTrustService;
import com.boxtool.tool.system.BrowserPolicyRequest;
import com.boxtool.tool.system.BrowserPolicyResultVO;
import com.boxtool.tool.system.BrowserPolicyStatusVO;
import com.boxtool.tool.system.BrowserType;
import com.boxtool.tool.system.PolicyScope;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统维护接口：浏览器扩展信任策略。
 *
 * <p>仅支持在 Windows 本机使用；写入策略键需要管理员授权，服务端会在直写失败后发起 UAC 提权。</p>
 */
@RestController
@RequestMapping("/app-api/tool")
public class BrowserExtTrustController {

    private final BrowserExtTrustService browserExtTrustService;

    public BrowserExtTrustController(BrowserExtTrustService browserExtTrustService) {
        this.browserExtTrustService = browserExtTrustService;
    }

    /**
     * 写入或移除扩展信任策略。
     *
     * @param request 请求体，例如 {"extensionIds":["abcdefghijklmnopabcdefghijklmnop"],
     *                "browser":"BOTH","scope":"MACHINE","action":"ALLOW"}
     * @return 各浏览器的处理结果
     */
    @PostMapping("/browser-ext-trust")
    public CommonResult<BrowserPolicyResultVO> apply(@Valid @RequestBody BrowserPolicyRequest request) {
        return CommonResult.success(browserExtTrustService.apply(request));
    }

    /**
     * 查询当前策略键中的白名单与阻止清单。
     *
     * @param browser 目标浏览器，默认 Chrome
     * @param scope   写入位置，默认本机
     * @return 策略现状
     */
    @GetMapping("/browser-ext-trust/status")
    public CommonResult<BrowserPolicyStatusVO> status(
            @RequestParam(name = "browser", defaultValue = "CHROME") BrowserType browser,
            @RequestParam(name = "scope", defaultValue = "MACHINE") PolicyScope scope) {
        return CommonResult.success(browserExtTrustService.status(browser, scope));
    }
}
