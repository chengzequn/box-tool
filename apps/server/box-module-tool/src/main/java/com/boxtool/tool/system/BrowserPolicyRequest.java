package com.boxtool.tool.system;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 浏览器扩展信任策略请求。
 */
@Data
public class BrowserPolicyRequest {

    /**
     * 扩展 ID，元素内可用逗号、分号或空白分隔多个，服务端统一小写去重
     */
    @NotEmpty(message = "请至少填写一个扩展 ID")
    @Size(max = 20, message = "单次最多处理 20 个扩展 ID")
    private List<@NotBlank(message = "扩展 ID 不能为空")
            @Size(max = 128, message = "扩展 ID 过长") String> extensionIds;

    /**
     * 目标浏览器，默认 Chrome 与 Edge 同时处理
     */
    @NotNull(message = "请选择目标浏览器")
    private BrowserType browser = BrowserType.BOTH;

    /**
     * 写入位置，默认本机（HKLM）
     */
    @NotNull(message = "请选择写入位置")
    private PolicyScope scope = PolicyScope.MACHINE;

    /**
     * 操作类型，默认允许
     */
    @NotNull(message = "请选择操作类型")
    private BrowserPolicyAction action = BrowserPolicyAction.ALLOW;

    /**
     * 允许时同时阻止白名单以外的扩展；移除时撤销该限制
     */
    private boolean blockOthers;
}
