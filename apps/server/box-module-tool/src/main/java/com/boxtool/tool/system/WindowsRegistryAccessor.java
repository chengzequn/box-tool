package com.boxtool.tool.system;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * Windows 注册表访问器：读取策略键、批量写入，必要时通过 UAC 提权。
 *
 * <p>只依赖系统自带的 {@code reg.exe} 与 {@code powershell.exe}；写入命令统一落到
 * 临时 .cmd 批处理中执行，避免逐条命令行转义。</p>
 */
@Slf4j
@Component
public class WindowsRegistryAccessor {

    private static final Duration QUERY_TIMEOUT = Duration.ofSeconds(15);

    private static final Duration APPLY_TIMEOUT = Duration.ofSeconds(30);

    private static final Duration ELEVATE_TIMEOUT = Duration.ofSeconds(180);

    private static final int MAX_OUTPUT_LINES = 20;

    private static final Charset CONSOLE_CHARSET = resolveConsoleCharset();

    /**
     * 当前运行环境是否为 Windows。
     *
     * @return 是否 Windows
     */
    public boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /**
     * 读取策略键下的序号值：值名为数字的按键名升序返回，非数字名（GPO / 手工 / 旧版本写入）
     * 的按 {@code reg query} 输出顺序追加在末尾，保证任何一条都不会被静默丢弃。
     *
     * @param keyPath 完整键路径，例如 HKEY_LOCAL_MACHINE\SOFTWARE\Policies\Google\Chrome\Xxx
     * @return 值列表，键不存在时返回空列表
     */
    public List<String> queryIndexedValues(String keyPath) {
        CommandResult result = run(List.of("reg.exe", "query", keyPath), QUERY_TIMEOUT);
        if (result.exitCode() != 0) {
            return List.of();
        }
        List<Map.Entry<Integer, String>> indexed = new ArrayList<>();
        List<String> unindexed = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            String[] parts = line.trim().split("\\s{2,}");
            if (parts.length < 3) {
                continue;
            }
            String value = parts[2].trim();
            if (value.isEmpty()) {
                continue;
            }
            try {
                indexed.add(Map.entry(Integer.parseInt(parts[0]), value));
            } catch (NumberFormatException ex) {
                unindexed.add(value);
            }
        }
        indexed.sort(Map.Entry.comparingByKey());
        List<String> ordered = indexed.stream().map(Map.Entry::getValue).toList();
        if (unindexed.isEmpty()) {
            return ordered;
        }
        List<String> combined = new ArrayList<>(ordered);
        combined.addAll(unindexed);
        return combined;
    }

    /**
     * 批量执行 reg 命令：先以当前权限执行，失败后通过 UAC 提权重试一次。
     *
     * @param commandLines reg 命令行，例如 reg add "键" /v "1" /t REG_SZ /d "id" /f
     * @return 执行结果
     */
    public ApplyOutcome apply(List<String> commandLines) {
        if (commandLines.isEmpty()) {
            return new ApplyOutcome(true, false, List.of());
        }
        Path batch = null;
        try {
            batch = writeBatch(commandLines);
            CommandResult direct = run(List.of("cmd.exe", "/c", batch.toString()), APPLY_TIMEOUT);
            if (direct.exitCode() == 0) {
                return new ApplyOutcome(true, false, List.of());
            }
            log.info("直接写入注册表失败，尝试提权 exit:{}, output:{}", direct.exitCode(), direct.output());
            CommandResult elevated = runElevated(batch);
            return new ApplyOutcome(elevated.exitCode() == 0, true, elevated.outputLines());
        } catch (IOException ex) {
            log.warn("注册表命令执行失败", ex);
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return new ApplyOutcome(false, false, List.of(message));
        } finally {
            deleteQuietly(batch);
        }
    }

    /**
     * 通过 UAC 提权执行批处理，退出码透传批处理的结果。
     *
     * @param batch 批处理文件
     * @return 执行结果
     */
    private CommandResult runElevated(Path batch) {
        String safePath = batch.toString().replace("'", "''");
        String script = "$p = Start-Process -FilePath 'cmd.exe' -ArgumentList '/c','\"" + safePath
                + "\"' -Verb RunAs -Wait -PassThru; exit $p.ExitCode";
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        return run(List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded),
                ELEVATE_TIMEOUT);
    }

    /**
     * 把命令列表写成批处理，任一命令失败即置失败标记。
     *
     * @param commandLines 命令列表
     * @return 批处理文件
     * @throws IOException 写入失败
     */
    private Path writeBatch(List<String> commandLines) throws IOException {
        StringBuilder builder = new StringBuilder("@echo off\r\nset \"FAIL=0\"\r\n");
        for (String line : commandLines) {
            builder.append(line).append("\r\n");
            builder.append("if errorlevel 1 set \"FAIL=1\"\r\n");
        }
        builder.append("if \"%FAIL%\"==\"1\" echo POLICY_WRITE_FAILED\r\n");
        builder.append("exit /b %FAIL%\r\n");
        Path batch = Files.createTempFile("boxtool-policy-", ".cmd");
        Files.writeString(batch, builder.toString(), StandardCharsets.US_ASCII);
        return batch;
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.debug("临时批处理删除失败 {}", path, ex);
        }
    }

    private CommandResult run(List<String> command, Duration timeout) {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                return new CommandResult(-1, "命令执行超时");
            }
            return new CommandResult(process.exitValue(),
                    new String(process.getInputStream().readAllBytes(), CONSOLE_CHARSET));
        } catch (IOException ex) {
            return new CommandResult(-1, "命令执行失败：" + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new CommandResult(-1, "命令执行被中断");
        }
    }

    private static Charset resolveConsoleCharset() {
        try {
            return Charset.forName("GBK");
        } catch (RuntimeException ex) {
            return Charset.defaultCharset();
        }
    }

    private record CommandResult(int exitCode, String output) {

        List<String> outputLines() {
            if (output == null || output.isBlank()) {
                return List.of();
            }
            return output.lines().map(String::trim).filter(line -> !line.isEmpty())
                    .limit(MAX_OUTPUT_LINES).toList();
        }
    }

    /**
     * 注册表写入结果。
     *
     * @param success     是否成功
     * @param elevated    是否经过 UAC 提权
     * @param outputLines 失败时的命令输出摘要
     */
    public record ApplyOutcome(boolean success, boolean elevated, List<String> outputLines) {
    }
}
