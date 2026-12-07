//! 浏览器扩展信任策略：本地通过 reg.exe 读写 Chrome / Edge 组策略白名单。
//!
//! 与服务端 `BrowserExtTrustService` / `WindowsRegistryAccessor` 保持同一套键路径、
//! 命令拼装与 UAC 提权策略，桌面端不依赖后端即可完成读写。

use std::io::Read;
use std::path::PathBuf;
use std::process::{Command, Stdio};
use std::thread;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use base64::engine::general_purpose::STANDARD as BASE64_STANDARD;
use base64::Engine as _;
use serde::{Deserialize, Serialize};

/// 扩展 ID 合法长度（a-p 共 32 位）。
const EXTENSION_ID_LEN: usize = 32;

const ALLOWLIST_KEY: &str = "ExtensionInstallAllowlist";

const BLOCKLIST_KEY: &str = "ExtensionInstallBlocklist";

const WILDCARD: &str = "*";

/// 失败提示里命令输出的最大长度。
const MAX_MESSAGE_LENGTH: usize = 200;

/// 失败提示里保留的命令输出行数。
const MAX_OUTPUT_LINES: usize = 10;

const QUERY_TIMEOUT: Duration = Duration::from_secs(15);

const APPLY_TIMEOUT: Duration = Duration::from_secs(30);

/// UAC 弹窗最长等待时间。
const ELEVATE_TIMEOUT: Duration = Duration::from_secs(180);

#[cfg(windows)]
use std::os::windows::process::CommandExt;

#[cfg(windows)]
const CREATE_NO_WINDOW: u32 = 0x0800_0000;

/// 浏览器定义：展示名与策略子键。
struct BrowserDef {
    name: &'static str,
    sub_key: &'static str,
}

const CHROME: BrowserDef = BrowserDef {
    name: "Chrome",
    sub_key: "SOFTWARE\\Policies\\Google\\Chrome",
};

const EDGE: BrowserDef = BrowserDef {
    name: "Edge",
    sub_key: "SOFTWARE\\Policies\\Microsoft\\Edge",
};

/// 前端传入的写入参数。
#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PolicyRequest {
    extension_ids: Vec<String>,
    browser: String,
    scope: String,
    action: String,
    block_others: bool,
}

/// 查询结果，结构与服务端 `BrowserPolicyStatusVO` 一致。
#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PolicyStatus {
    browser: String,
    hive: String,
    key_path: String,
    allowlist: Vec<String>,
    blocklist: Vec<String>,
}

/// 单个浏览器的写入明细，结构与服务端 `BrowserPolicyEntryVO` 一致。
#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PolicyEntry {
    browser: String,
    hive: String,
    key_path: String,
    allowlist: Vec<String>,
    added: Vec<String>,
    removed: Vec<String>,
    blocked_others: bool,
}

/// 写入结果，结构与服务端 `BrowserPolicyResultVO` 一致。
#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PolicyResult {
    action: String,
    scope: String,
    entries: Vec<PolicyEntry>,
    elevated: bool,
    message: String,
}

/// 待写入的浏览器策略。
struct PendingEntry {
    browser: &'static str,
    allow_key: String,
    current_allow: Vec<String>,
    target_allow: Vec<String>,
    target_block: Vec<String>,
}

/// 单次命令执行结果。
struct RunOutput {
    exit_code: i32,
    output: String,
}

/// 批处理执行结果。
struct BatchOutcome {
    success: bool,
    elevated: bool,
    output_lines: Vec<String>,
}

/// 查询指定浏览器的当前策略；BOTH / 未知值按 Chrome 处理，与服务端一致。
pub fn status(browser: &str, scope: &str) -> PolicyStatus {
    let hive = resolve_scope(scope);
    let target = status_target(browser);
    let allow_key = policy_key(hive, target.sub_key, ALLOWLIST_KEY);
    let block_key = policy_key(hive, target.sub_key, BLOCKLIST_KEY);
    PolicyStatus {
        browser: target.name.to_string(),
        hive: hive.to_string(),
        key_path: allow_key.clone(),
        allowlist: query_indexed_values(&allow_key),
        blocklist: query_indexed_values(&block_key),
    }
}

/// 写入或移除扩展信任策略：先算目标清单并拼装 reg 命令，再批量执行。
pub fn apply(request: PolicyRequest) -> Result<PolicyResult, String> {
    let ids = normalize_ids(&request.extension_ids)?;
    let hive = resolve_scope(&request.scope);
    let action = if request.action.trim().eq_ignore_ascii_case("REMOVE") {
        "REMOVE"
    } else {
        "ALLOW"
    };

    let mut command_lines: Vec<String> = Vec::new();
    let mut pending: Vec<PendingEntry> = Vec::new();
    for target in apply_targets(&request.browser) {
        let allow_key = policy_key(hive, target.sub_key, ALLOWLIST_KEY);
        let block_key = policy_key(hive, target.sub_key, BLOCKLIST_KEY);
        let current_allow = query_indexed_values(&allow_key);
        let current_block = query_indexed_values(&block_key);
        let target_allow = next_allowlist(&current_allow, &ids, action);
        let target_block = next_blocklist(&current_block, request.block_others, action);
        rebuild_commands(&allow_key, &current_allow, &target_allow, &mut command_lines);
        rebuild_commands(&block_key, &current_block, &target_block, &mut command_lines);
        pending.push(PendingEntry {
            browser: target.name,
            allow_key,
            current_allow,
            target_allow,
            target_block,
        });
    }

    let outcome = apply_commands(&command_lines);
    if !outcome.success {
        return Err(build_failure_message(&outcome));
    }

    let entries = pending
        .iter()
        .map(|entry| PolicyEntry {
            browser: entry.browser.to_string(),
            hive: hive.to_string(),
            key_path: entry.allow_key.clone(),
            allowlist: query_indexed_values(&entry.allow_key),
            added: diff(&entry.target_allow, &entry.current_allow),
            removed: diff(&entry.current_allow, &entry.target_allow),
            blocked_others: entry.target_block.iter().any(|value| value == WILDCARD),
        })
        .collect();

    Ok(PolicyResult {
        action: action.to_string(),
        scope: scope_code(hive).to_string(),
        entries,
        elevated: outcome.elevated,
        message: build_success_message(action, ids.len(), outcome.elevated),
    })
}

/// 写入位置解析：仅 USER 走 HKCU，其余按本机处理。
fn resolve_scope(scope: &str) -> &'static str {
    if scope.trim().eq_ignore_ascii_case("USER") {
        "HKEY_CURRENT_USER"
    } else {
        "HKEY_LOCAL_MACHINE"
    }
}

/// 展示用的作用域代码。
fn scope_code(hive: &str) -> &'static str {
    if hive == "HKEY_CURRENT_USER" {
        "USER"
    } else {
        "MACHINE"
    }
}

/// 查询目标：EDGE 用 Edge，其余按 Chrome 处理。
fn status_target(browser: &str) -> &'static BrowserDef {
    if browser.trim().eq_ignore_ascii_case("EDGE") {
        &EDGE
    } else {
        &CHROME
    }
}

/// 写入目标列表：BOTH / 未知值同时处理 Chrome 与 Edge。
fn apply_targets(browser: &str) -> Vec<&'static BrowserDef> {
    match browser.trim().to_ascii_uppercase().as_str() {
        "CHROME" => vec![&CHROME],
        "EDGE" => vec![&EDGE],
        _ => vec![&CHROME, &EDGE],
    }
}

/// 拼出完整策略键路径。
fn policy_key(hive: &str, sub_key: &str, key_name: &str) -> String {
    format!("{}\\{}\\{}", hive, sub_key, key_name)
}

/// 读取策略键下的序号值：值名为数字的按名升序，非数字名按输出顺序追加，
/// 保证 GPO / 手工写入的任何一条都不会被静默丢弃。
fn query_indexed_values(key_path: &str) -> Vec<String> {
    let result = run("reg.exe", &["query", key_path], QUERY_TIMEOUT);
    if result.exit_code != 0 {
        return Vec::new();
    }
    let mut indexed: Vec<(i64, String)> = Vec::new();
    let mut unindexed: Vec<String> = Vec::new();
    for line in result.output.lines() {
        let parts = split_columns(line);
        if parts.len() < 3 {
            continue;
        }
        let value = parts[2].trim().to_string();
        if value.is_empty() {
            continue;
        }
        match parts[0].trim().parse::<i64>() {
            Ok(index) => indexed.push((index, value)),
            Err(_) => unindexed.push(value),
        }
    }
    indexed.sort_by_key(|entry| entry.0);
    let mut ordered: Vec<String> = indexed.into_iter().map(|entry| entry.1).collect();
    ordered.extend(unindexed);
    ordered
}

/// 按「两个以上空白」切分 reg 输出行，保留数据值中的单个空格。
fn split_columns(line: &str) -> Vec<String> {
    let mut parts: Vec<String> = Vec::new();
    let mut current = String::new();
    let mut spaces = 0usize;
    for ch in line.trim().chars() {
        if ch.is_whitespace() {
            spaces += 1;
            if spaces == 1 && !current.is_empty() {
                current.push(' ');
            }
        } else {
            if spaces >= 2 && !current.is_empty() {
                parts.push(std::mem::take(&mut current));
            }
            spaces = 0;
            current.push(ch);
        }
    }
    if !current.trim().is_empty() {
        parts.push(current.trim().to_string());
    }
    parts
}

/// 归一化扩展 ID：支持逗号、分号、空白分隔，统一小写去重。
fn normalize_ids(raw_ids: &[String]) -> Result<Vec<String>, String> {
    let mut normalized: Vec<String> = Vec::new();
    for raw in raw_ids {
        for token in raw.split([',', ';', ' ', '\t', '\r', '\n']) {
            let id = token.trim().to_lowercase();
            if id.is_empty() {
                continue;
            }
            if !is_valid_extension_id(&id) {
                return Err(format!("扩展 ID「{}」不合法：应为 32 位 a-p 字符", token.trim()));
            }
            if !normalized.contains(&id) {
                normalized.push(id);
            }
        }
    }
    if normalized.is_empty() {
        return Err("请至少填写一个扩展 ID".to_string());
    }
    Ok(normalized)
}

fn is_valid_extension_id(id: &str) -> bool {
    id.len() == EXTENSION_ID_LEN && id.chars().all(|ch| ('a'..='p').contains(&ch))
}

/// 计算写入后的白名单。
fn next_allowlist(current: &[String], ids: &[String], action: &str) -> Vec<String> {
    if action == "REMOVE" {
        return current.iter().filter(|id| !ids.contains(*id)).cloned().collect();
    }
    let mut next = current.to_vec();
    for id in ids {
        if !next.contains(id) {
            next.push(id.clone());
        }
    }
    next
}

/// 计算写入后的阻止清单。
fn next_blocklist(current: &[String], block_others: bool, action: &str) -> Vec<String> {
    if !block_others {
        return current.to_vec();
    }
    if action == "REMOVE" {
        return current.iter().filter(|value| value.as_str() != WILDCARD).cloned().collect();
    }
    if current.iter().any(|value| value == WILDCARD) {
        return current.to_vec();
    }
    let mut next = current.to_vec();
    next.push(WILDCARD.to_string());
    next
}

/// 以键为单位重建策略：先删整键，再按 1..N 连续编号写入目标值。
fn rebuild_commands(key_path: &str, current: &[String], target: &[String], commands: &mut Vec<String>) {
    if current == target {
        return;
    }
    if !current.is_empty() {
        commands.push(format!("reg delete \"{}\" /f", key_path));
    }
    for (index, value) in target.iter().enumerate() {
        commands.push(format!(
            "reg add \"{}\" /v \"{}\" /t REG_SZ /d \"{}\" /f",
            key_path,
            index + 1,
            value
        ));
    }
}

fn diff(source: &[String], exclude: &[String]) -> Vec<String> {
    source.iter().filter(|value| !exclude.contains(*value)).cloned().collect()
}

/// 批量执行 reg 命令：先以当前权限执行，失败后通过 UAC 提权重试一次。
fn apply_commands(command_lines: &[String]) -> BatchOutcome {
    if command_lines.is_empty() {
        return BatchOutcome {
            success: true,
            elevated: false,
            output_lines: Vec::new(),
        };
    }
    let batch = match write_batch(command_lines) {
        Ok(path) => path,
        Err(message) => {
            return BatchOutcome {
                success: false,
                elevated: false,
                output_lines: vec![message],
            }
        }
    };
    let batch_path = batch.to_string_lossy().into_owned();
    let direct = run("cmd.exe", &["/c", batch_path.as_str()], APPLY_TIMEOUT);
    if direct.exit_code == 0 {
        delete_batch(&batch);
        return BatchOutcome {
            success: true,
            elevated: false,
            output_lines: Vec::new(),
        };
    }
    // 直接写入失败（常见于 HKLM 需要管理员），弹 UAC 提权重试一次
    let script = elevation_script(&batch_path);
    let encoded = encode_utf16le_base64(&script);
    let elevated = run(
        "powershell.exe",
        &["-NoProfile", "-NonInteractive", "-EncodedCommand", encoded.as_str()],
        ELEVATE_TIMEOUT,
    );
    delete_batch(&batch);
    BatchOutcome {
        success: elevated.exit_code == 0,
        elevated: true,
        output_lines: output_lines(&elevated.output),
    }
}

/// 通过 UAC 提权执行批处理，退出码透传批处理的结果。
fn elevation_script(batch_path: &str) -> String {
    let safe_path = batch_path.replace('\'', "''");
    format!(
        "$p = Start-Process -FilePath 'cmd.exe' -ArgumentList '/c','\"{}\"' -Verb RunAs -Wait -PassThru; exit $p.ExitCode",
        safe_path
    )
}

/// 把脚本编码为 powershell -EncodedCommand 所需的 UTF-16LE Base64。
fn encode_utf16le_base64(text: &str) -> String {
    let bytes: Vec<u8> = text
        .encode_utf16()
        .flat_map(|unit| [unit as u8, (unit >> 8) as u8])
        .collect();
    BASE64_STANDARD.encode(bytes)
}

/// 把命令列表写成临时批处理，任一命令失败即置失败标记。
fn write_batch(command_lines: &[String]) -> Result<PathBuf, String> {
    let mut script = String::from("@echo off\r\nset \"FAIL=0\"\r\n");
    for line in command_lines {
        script.push_str(line);
        script.push_str("\r\nif errorlevel 1 set \"FAIL=1\"\r\n");
    }
    script.push_str("if \"%FAIL%\"==\"1\" echo POLICY_WRITE_FAILED\r\nexit /b %FAIL%\r\n");
    let stamp = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_nanos())
        .unwrap_or_default();
    let path = std::env::temp_dir().join(format!("boxtool-policy-{}.cmd", stamp));
    std::fs::write(&path, script.as_bytes()).map_err(|error| format!("写入临时批处理失败: {}", error))?;
    Ok(path)
}

fn delete_batch(path: &PathBuf) {
    let _ = std::fs::remove_file(path);
}

/// 执行外部命令并限时等待；启动失败 / 超时统一返回退出码 -1。
fn run(program: &str, args: &[&str], timeout: Duration) -> RunOutput {
    let mut builder = Command::new(program);
    builder.args(args).stdout(Stdio::piped()).stderr(Stdio::piped());
    #[cfg(windows)]
    builder.creation_flags(CREATE_NO_WINDOW);

    let mut child = match builder.spawn() {
        Ok(child) => child,
        Err(error) => return RunOutput { exit_code: -1, output: format!("命令执行失败：{}", error) },
    };

    let stdout_handle = child.stdout.take().map(|mut pipe| {
        thread::spawn(move || {
            let mut buffer = Vec::new();
            let _ = pipe.read_to_end(&mut buffer);
            buffer
        })
    });
    let stderr_handle = child.stderr.take().map(|mut pipe| {
        thread::spawn(move || {
            let mut buffer = Vec::new();
            let _ = pipe.read_to_end(&mut buffer);
            buffer
        })
    });

    let started = Instant::now();
    let mut status = None;
    while started.elapsed() < timeout {
        match child.try_wait() {
            Ok(Some(finished)) => {
                status = Some(finished);
                break;
            }
            Ok(None) => thread::sleep(Duration::from_millis(80)),
            Err(error) => {
                let _ = child.kill();
                return RunOutput { exit_code: -1, output: format!("命令执行失败：{}", error) };
            }
        }
    }
    let Some(status) = status else {
        let _ = child.kill();
        let _ = child.wait();
        return RunOutput { exit_code: -1, output: "命令执行超时".to_string() };
    };

    let stdout = stdout_handle
        .and_then(|handle| handle.join().ok())
        .unwrap_or_default();
    let stderr = stderr_handle
        .and_then(|handle| handle.join().ok())
        .unwrap_or_default();
    let mut output = String::from_utf8_lossy(&stdout).to_string();
    let error_text = String::from_utf8_lossy(&stderr).to_string();
    if !error_text.is_empty() {
        if !output.is_empty() && !output.ends_with('\n') {
            output.push('\n');
        }
        output.push_str(&error_text);
    }
    RunOutput {
        exit_code: status.code().unwrap_or(-1),
        output,
    }
}

/// 截取失败提示用的命令输出摘要。
fn output_lines(output: &str) -> Vec<String> {
    output
        .lines()
        .map(str::trim)
        .filter(|line| !line.is_empty())
        .take(MAX_OUTPUT_LINES)
        .map(str::to_string)
        .collect()
}

fn build_success_message(action: &str, count: usize, elevated: bool) -> String {
    let prefix = if action == "REMOVE" { "已移除 " } else { "已允许 " };
    let suffix = if elevated { "（经管理员授权写入）" } else { "" };
    format!("{}{} 个扩展，重启浏览器或到策略页重新加载后生效{}", prefix, count, suffix)
}

fn build_failure_message(outcome: &BatchOutcome) -> String {
    if outcome.output_lines.is_empty() {
        return "写入注册表策略失败：请在 UAC 弹窗中选择「是」后重试".to_string();
    }
    let mut detail = outcome.output_lines.join("；");
    if detail.chars().count() > MAX_MESSAGE_LENGTH {
        detail = detail.chars().take(MAX_MESSAGE_LENGTH).collect::<String>() + "…";
    }
    format!("写入注册表策略失败：{}", detail)
}
