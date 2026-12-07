package com.boxtool.tool.system;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 浏览器扩展信任策略：把扩展 ID 写入 Chrome / Edge 的 ExtensionInstallAllowlist。
 *
 * <p>解压版（unpacked）扩展在稳定版浏览器中会被标记为不受信任并停用，写入组策略白名单后
 * 可保持启用。Policies 键默认只允许管理员写入，服务端先尝试直写，失败后通过 UAC 提权重试。</p>
 */
@Slf4j
@Component
public class BrowserExtTrustService {

    private static final Pattern EXTENSION_ID_PATTERN = Pattern.compile("^[a-p]{32}$");

    private static final String ALLOWLIST_KEY = "ExtensionInstallAllowlist";

    private static final String BLOCKLIST_KEY = "ExtensionInstallBlocklist";

    private static final String WILDCARD = "*";

    private static final int MAX_MESSAGE_LENGTH = 200;

    private final WindowsRegistryAccessor registryAccessor;

    public BrowserExtTrustService(WindowsRegistryAccessor registryAccessor) {
        this.registryAccessor = registryAccessor;
    }

    /**
     * 查询指定浏览器的当前策略。
     *
     * @param browser 目标浏览器，BOTH 按 Chrome 处理
     * @param scope   写入位置，为空按本机处理
     * @return 策略现状
     */
    public BrowserPolicyStatusVO status(BrowserType browser, PolicyScope scope) {
        ensureWindows();
        BrowserType target = browser == null || browser == BrowserType.BOTH ? BrowserType.CHROME : browser;
        PolicyScope safeScope = scope == null ? PolicyScope.MACHINE : scope;
        String allowKey = policyKeyPath(target, safeScope, ALLOWLIST_KEY);
        return new BrowserPolicyStatusVO(target.getDisplayName(), safeScope.getHivePath(), allowKey,
                registryAccessor.queryIndexedValues(allowKey),
                registryAccessor.queryIndexedValues(policyKeyPath(target, safeScope, BLOCKLIST_KEY)));
    }

    /**
     * 写入或移除扩展信任策略。
     *
     * @param request 请求参数
     * @return 处理结果
     */
    public BrowserPolicyResultVO apply(BrowserPolicyRequest request) {
        ensureWindows();
        List<String> ids = normalizeIds(request.getExtensionIds());
        PolicyScope scope = request.getScope() == null ? PolicyScope.MACHINE : request.getScope();
        BrowserType browser = request.getBrowser() == null ? BrowserType.BOTH : request.getBrowser();
        BrowserPolicyAction action = request.getAction() == null ? BrowserPolicyAction.ALLOW : request.getAction();

        List<String> commandLines = new ArrayList<>();
        List<PendingEntry> pending = new ArrayList<>();
        for (BrowserType target : browser.targets()) {
            String allowKey = policyKeyPath(target, scope, ALLOWLIST_KEY);
            String blockKey = policyKeyPath(target, scope, BLOCKLIST_KEY);
            List<String> currentAllow = registryAccessor.queryIndexedValues(allowKey);
            List<String> currentBlock = registryAccessor.queryIndexedValues(blockKey);
            List<String> targetAllow = nextAllowlist(currentAllow, ids, action);
            List<String> targetBlock = nextBlocklist(currentBlock, request.isBlockOthers(), action);
            rebuildCommands(allowKey, currentAllow, targetAllow, commandLines);
            rebuildCommands(blockKey, currentBlock, targetBlock, commandLines);
            pending.add(new PendingEntry(target, allowKey, currentAllow, targetAllow, targetBlock));
        }

        WindowsRegistryAccessor.ApplyOutcome outcome = registryAccessor.apply(commandLines);
        if (!outcome.success()) {
            log.warn("浏览器策略写入失败 action:{}, scope:{}, output:{}", action, scope, outcome.outputLines());
            throw new ServiceException(ErrorCode.POLICY_WRITE_FAILED, buildFailureMessage(outcome));
        }

        List<BrowserPolicyEntryVO> entries = new ArrayList<>();
        for (PendingEntry entry : pending) {
            List<String> finalAllow = registryAccessor.queryIndexedValues(entry.allowKey());
            entries.add(new BrowserPolicyEntryVO(entry.browser().getDisplayName(), scope.getHivePath(),
                    entry.allowKey(), finalAllow, diff(entry.targetAllow(), entry.currentAllow()),
                    diff(entry.currentAllow(), entry.targetAllow()), entry.targetBlock().contains(WILDCARD)));
        }
        log.info("浏览器策略已更新 action:{}, scope:{}, ids:{}, elevated:{}",
                action, scope, ids, outcome.elevated());
        return new BrowserPolicyResultVO(action.name(), scope.name(), entries, outcome.elevated(),
                buildSuccessMessage(action, ids.size(), outcome.elevated()));
    }

    /**
     * 计算写入后的白名单。
     */
    private List<String> nextAllowlist(List<String> current, List<String> ids, BrowserPolicyAction action) {
        if (action == BrowserPolicyAction.REMOVE) {
            return current.stream().filter(id -> !ids.contains(id)).toList();
        }
        List<String> next = new ArrayList<>(current);
        for (String id : ids) {
            if (!next.contains(id)) {
                next.add(id);
            }
        }
        return next;
    }

    /**
     * 计算写入后的阻止清单。
     */
    private List<String> nextBlocklist(List<String> current, boolean blockOthers, BrowserPolicyAction action) {
        if (!blockOthers) {
            return current;
        }
        if (action == BrowserPolicyAction.REMOVE) {
            return current.stream().filter(value -> !WILDCARD.equals(value)).toList();
        }
        if (current.contains(WILDCARD)) {
            return current;
        }
        List<String> next = new ArrayList<>(current);
        next.add(WILDCARD);
        return next;
    }

    /**
     * 以键为单位重建策略：先删整键，再按 1..N 连续编号写入目标值。
     */
    private void rebuildCommands(String keyPath, List<String> current, List<String> target,
                                 List<String> commandLines) {
        if (current.equals(target)) {
            return;
        }
        if (!current.isEmpty()) {
            commandLines.add("reg delete \"" + keyPath + "\" /f");
        }
        for (int i = 0; i < target.size(); i++) {
            commandLines.add("reg add \"" + keyPath + "\" /v \"" + (i + 1) + "\" /t REG_SZ /d \""
                    + target.get(i) + "\" /f");
        }
    }

    private List<String> diff(List<String> source, List<String> exclude) {
        return source.stream().filter(value -> !exclude.contains(value)).toList();
    }

    /**
     * 归一化扩展 ID：支持逗号、分号、空白分隔，统一小写去重。
     */
    private List<String> normalizeIds(List<String> rawIds) {
        Set<String> normalized = new LinkedHashSet<>();
        if (rawIds != null) {
            for (String raw : rawIds) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                for (String token : raw.split("[,;\\s]+")) {
                    String id = token.trim().toLowerCase(Locale.ROOT);
                    if (id.isEmpty()) {
                        continue;
                    }
                    if (!EXTENSION_ID_PATTERN.matcher(id).matches()) {
                        throw new ServiceException(ErrorCode.EXTENSION_ID_INVALID,
                                "扩展 ID「" + token.trim() + "」不合法：应为 32 位 a-p 字符");
                    }
                    normalized.add(id);
                }
            }
        }
        if (normalized.isEmpty()) {
            throw new ServiceException(ErrorCode.BAD_REQUEST, "请至少填写一个扩展 ID");
        }
        return new ArrayList<>(normalized);
    }

    private void ensureWindows() {
        if (!registryAccessor.isWindows()) {
            throw new ServiceException(ErrorCode.PLATFORM_NOT_SUPPORTED);
        }
    }

    private String policyKeyPath(BrowserType browser, PolicyScope scope, String keyName) {
        return scope.getHivePath() + "\\" + browser.getPolicySubKey() + "\\" + keyName;
    }

    private String buildSuccessMessage(BrowserPolicyAction action, int count, boolean elevated) {
        String prefix = action == BrowserPolicyAction.REMOVE ? "已移除 " : "已允许 ";
        String suffix = elevated ? "（经管理员授权写入）" : "";
        return prefix + count + " 个扩展，重启浏览器或到策略页重新加载后生效" + suffix;
    }

    private String buildFailureMessage(WindowsRegistryAccessor.ApplyOutcome outcome) {
        if (outcome.outputLines().isEmpty()) {
            return "写入注册表策略失败：请在 UAC 弹窗中选择「是」后重试";
        }
        String detail = String.join("；", outcome.outputLines());
        if (detail.length() > MAX_MESSAGE_LENGTH) {
            detail = detail.substring(0, MAX_MESSAGE_LENGTH) + "…";
        }
        return "写入注册表策略失败：" + detail;
    }

    /**
     * 待写入的浏览器策略。
     */
    private record PendingEntry(BrowserType browser,
                                String allowKey,
                                List<String> currentAllow,
                                List<String> targetAllow,
                                List<String> targetBlock) {
    }
}
