package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 统一运维入口 scripts/lastwar.py 的静态门禁与真实执行验收。
 *
 * <p>对应 change adopt-picocli-and-unify-scripts 的 unified-dev-scripts Scenario
 * S7 / S8 / S9 / S11 / S12 / S13；每个测试方法名带对应编号，便于追溯。
 */
@DisplayName("统一脚本入口：功能集、清理分级与精确停服")
class UnifiedDevScriptsContractTest {

    /** 完整功能集：--help 输出 SHALL 列出全部子命令名。 */
    private static final String[] SUBCOMMANDS = {
        "build", "clean", "clean-db", "clean-logs", "run", "run-cluster",
        "start", "stop", "restart", "status", "logs", "test", "check",
        "format", "docker", "doctor", "env-check", "bench", "version", "help"
    };

    private static final String ENTRY = "scripts/lastwar.py";

    /** S7：真实运行 --help，输出 SHALL 包含全部子命令名，且入口唯一。 */
    @Test
    void scenarioS7_singleEntryWithFullCommandSet() {
        RunResult help = runPython(List.of("--help"), null);
        assertEquals(0, help.exitCode, "--help should exit 0");
        for (String name : SUBCOMMANDS) {
            assertTrue(help.output.contains(name), "--help output missing subcommand " + name);
        }
        assertTrue(Files.isRegularFile(repoRoot().resolve(ENTRY)), "unified entry must exist");
    }

    /** S8：version / env-check / doctor 的 dry 路径 SHALL 正常退出，且外部命令不经过 shell。 */
    @Test
    void scenarioS8_subcommandsAreExecutableWithoutShell() {
        assertEquals(0, runPython(List.of("version"), null).exitCode, "version should exit 0");
        assertEquals(0, runPython(List.of("env-check"), null).exitCode, "env-check should exit 0");
        assertEquals(0, runPython(List.of("doctor"), null).exitCode, "doctor should exit 0");
        String source = read(ENTRY);
        assertFalse(source.contains("shell=True"), "subprocess MUST NOT go through a shell");
        assertTrue(source.contains("subprocess.run(argv"), "external commands should use list form");
        assertTrue(source.contains("shutil.which"), "external tools should be resolved by shutil.which");
    }

    /** S9：全库 SHALL NOT 残留 .bat / .ps1 / .sh，scripts/python/ 一次性脚本 SHALL 清零。 */
    @Test
    void scenarioS9_noCrossPlatformOrOneOffScriptsRemain() throws IOException {
        List<String> offenders = new ArrayList<>();
        collectBySuffix(repoRoot(), ".bat", offenders);
        collectBySuffix(repoRoot(), ".ps1", offenders);
        collectBySuffix(repoRoot(), ".sh", offenders);
        assertTrue(offenders.isEmpty(), "OS-split scripts remain: " + offenders);
        Path pythonDir = repoRoot().resolve("scripts/python");
        if (Files.isDirectory(pythonDir)) {
            List<String> oneOff = new ArrayList<>();
            collectBySuffix(pythonDir, ".py", oneOff);
            assertTrue(oneOff.isEmpty(), "legacy one-off scripts remain: " + oneOff);
        }
        String dockerfile = read("scripts/docker/Dockerfile");
        assertFalse(dockerfile.contains("start-all.sh"), "Dockerfile must not reference deleted .sh");
        assertFalse(dockerfile.contains("stop-all.sh"), "Dockerfile must not reference deleted .sh");
    }

    /** S10：Docker 部署文件 SHALL 保留可执行 jar 与显式 --mode=ALL_IN_ONE 契约。 */
    @Test
    void scenarioS10_deployFilesKeepExecJarContract() {
        String[] files = {
            "scripts/docker/Dockerfile", "scripts/docker/docker-compose.yml",
            "scripts/docker/update_docker.py", ENTRY
        };
        for (String rel : files) {
            String content = read(rel);
            assertTrue(content.contains("-1.0.0-exec.jar"), rel + " lost -exec.jar naming");
            assertTrue(content.contains("--mode=ALL_IN_ONE"), rel + " lost explicit mode");
            assertFalse(content.contains("--spring.profiles.active"), rel + " still has Spring profile");
        }
    }

    /** S11：clean-db / clean-logs --dry-run SHALL 不删除任何文件。 */
    @Test
    void scenarioS11_dryRunDeletesNothing(@TempDir Path tempDir) throws IOException {
        Path data = Files.createDirectories(tempDir.resolve("data"));
        Path logs = Files.createDirectories(tempDir.resolve("logs"));
        Path db = Files.writeString(data.resolve("dev.db"), "sentinel", StandardCharsets.UTF_8);
        Path wal = Files.writeString(data.resolve("dev.db-wal"), "sentinel", StandardCharsets.UTF_8);
        Path log = Files.writeString(logs.resolve("app.log"), "sentinel", StandardCharsets.UTF_8);
        assertEquals(0, runPython(List.of("clean-db", "--dry-run"), tempDir).exitCode);
        assertEquals(0, runPython(List.of("clean-logs", "--dry-run"), tempDir).exitCode);
        assertTrue(Files.exists(db), "dry-run must keep dev.db");
        assertTrue(Files.exists(wal), "dry-run must keep dev.db-wal");
        assertTrue(Files.exists(log), "dry-run must keep app.log");
    }

    /** S12：clean-db SHALL 同时覆盖两种 .db 口径与 -wal / -shm 伴随文件。 */
    @Test
    void scenarioS12_cleanDbCoversBothNamesAndCompanions() {
        String source = read(ENTRY);
        assertTrue(source.contains("dev.db"), "must cover ServerConfig.xml dev.db");
        assertTrue(source.contains("lastwar_dev.db"), "must cover README lastwar_dev.db");
        assertTrue(source.contains("DB_BASENAMES = (\"dev.db\", \"lastwar_dev.db\")"),
            "both names must stay in the explicit DB_BASENAMES constant");
        assertTrue(source.contains("-wal"), "must cover -wal companion");
        assertTrue(source.contains("-shm"), "must cover -shm companion");
    }

    /** S13：stop SHALL 逐 pid 停止，SHALL NOT 用批量匹配或按进程名的杀进程写法。 */
    @Test
    void scenarioS13_preciseStopWithoutBatchKill() {
        String source = read(ENTRY);
        assertTrue(source.contains("pid_file"), "stop should read pid files");
        assertTrue(source.contains("stop_one"), "stop should iterate per pid");
        assertFalse(source.contains("pkill -f"), "pattern-based batch kill is forbidden");
        assertFalse(source.contains("taskkill /IM"), "process-name batch kill is forbidden");
        assertFalse(source.contains("pkill"), "no pkill at all");
    }

    /** 命令执行结果。 */
    private static final class RunResult {
        private final int exitCode;
        private final String output;

        private RunResult(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }
    }

    /** 真实运行 scripts/lastwar.py；tempDir 非空时把数据/日志/pid 目录重定向到临时目录。 */
    private static RunResult runPython(List<String> args, Path tempDir) {
        List<String> command = new ArrayList<>();
        command.add(pythonExecutable());
        command.add(repoRoot().resolve(ENTRY).toString());
        command.addAll(args);
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(repoRoot().toFile());
        builder.redirectErrorStream(true);
        if (tempDir != null) {
            builder.environment().put("LASTWAR_DATA_DIR", tempDir.resolve("data").toString());
            builder.environment().put("LASTWAR_LOG_DIR", tempDir.resolve("logs").toString());
            builder.environment().put("LASTWAR_PID_DIR", tempDir.resolve("pids").toString());
        }
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return new RunResult(process.waitFor(), output);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to run " + ENTRY, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running " + ENTRY, e);
        }
    }

    /** 探测可用的 Python 3 解释器（Windows 常为 python，Linux 常为 python3）。 */
    private static String pythonExecutable() {
        String[] candidates = {"python", "python3"};
        for (String candidate : candidates) {
            try {
                Process probe = new ProcessBuilder(candidate, "--version")
                    .directory(repoRoot().toFile()).redirectErrorStream(true).start();
                probe.getInputStream().readAllBytes();
                if (probe.waitFor() == 0) {
                    return candidate;
                }
            } catch (IOException e) {
                // 该候选不存在，尝试下一个
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while probing Python", e);
            }
        }
        throw new IllegalStateException("Python 3 not found (tried python, python3)");
    }

    /** 递归收集指定后缀文件（排除 .git / target / generated-sources / __pycache__）。 */
    private static void collectBySuffix(Path dir, String suffix, List<String> out) throws IOException {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                String name = entry.getFileName().toString();
                if (Files.isDirectory(entry)) {
                    if (".git".equals(name) || "target".equals(name)
                        || "generated-sources".equals(name) || "__pycache__".equals(name)) {
                        continue;
                    }
                    collectBySuffix(entry, suffix, out);
                } else if (name.endsWith(suffix)) {
                    out.add(repoRoot().relativize(entry).toString());
                }
            }
        }
    }

    /** 读取仓库内文本文件。 */
    private static String read(String rel) {
        try {
            return Files.readString(repoRoot().resolve(rel), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + rel, e);
        }
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
