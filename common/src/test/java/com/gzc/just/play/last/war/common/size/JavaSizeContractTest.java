package com.gzc.just.play.last.war.common.size;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Java 源文件规模门禁的接入与判据验收。
 *
 * <p>静态部分锁定门禁已挂进 check_all.py 第 12 步且阈值口径齐全；动态部分
 * 在真实仓库上全量执行一次门禁，确认零违规、零 stale。
 */
@DisplayName("Java 源文件规模：门禁接入与判据")
class JavaSizeContractTest {

    private static final String GATE = "scripts/ci/check_java_size.py";

    private static final String ALLOWLIST = "scripts/ci/java_size_allowlist.txt";

    private static final String ENTRY = "scripts/ci/check_all.py";

    /** S1：门禁 SHALL 作为第 12 步全量静态扫描接入统一入口。 */
    @Test
    @DisplayName("S1 门禁脚本 SHALL 接入 check_all.py 第 12 步")
    void scenarioS1_gateIsWiredIntoCheckAll() {
        String entry = read(ENTRY);
        assertTrue(entry.contains("check_java_size.py"), "gate script must be referenced");
        assertTrue(entry.contains("[12/20] java size"), "gate must be step 12 of 18");
        assertTrue(entry.contains("str(size_script), \"--root\", str(root), \"--all\""),
            "gate must run with --all full scan");
        assertTrue(entry.contains("size_script"), "check_all SHALL 校验门禁脚本存在");
    }

    /** S2：阈值 SHALL 为单类 2000 / 单方法 200 有效行，且含口径自测与 STALE 销项。 */
    @Test
    @DisplayName("S2 判据 SHALL 覆盖阈值、口径与销项")
    void scenarioS2_gateKeepsFullJudgement() {
        String gate = read(GATE);
        assertTrue(gate.contains("CLASS_LIMIT = 2000"), "class limit must be 2000 effective lines");
        assertTrue(gate.contains("METHOD_LIMIT = 200"), "method limit must be 200 effective lines");
        assertTrue(gate.contains("strip_comments"), "comments and blank lines must be excluded");
        assertTrue(gate.contains("all_java_files") && gate.contains("changed_java_files"),
            "full scan and incremental ratchet must both exist");
        assertTrue(gate.contains("STALE"), "allowlist stale detection must exist");
        assertTrue(gate.contains("run_self_test"), "self-test true-red cases must exist");
        String allowlist = read(ALLOWLIST);
        assertTrue(allowlist.contains("STALE"), "allowlist header must document stale eviction");
    }

    /** S3：真实仓库上全量执行门禁 SHALL 零违规、零 stale。 */
    @Test
    @DisplayName("S3 当前仓库 SHALL 通过门禁")
    void scenarioS3_repositoryPassesTheGate() {
        RunResult result = runGate(repoRoot());
        assertEquals(0, result.exitCode, "gate output: " + result.output);
        assertTrue(result.output.contains("violations=0 stale=0"), "gate output: " + result.output);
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

    /** 以指定仓库根真实全量执行门禁脚本。 */
    private static RunResult runGate(Path root) {
        List<String> command = new ArrayList<>();
        command.add(pythonExecutable());
        command.add(repoRoot().resolve(GATE).toString());
        command.add("--root");
        command.add(root.toString());
        command.add("--all");
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(repoRoot().toFile());
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return new RunResult(process.waitFor(), output);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to run java size gate", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running java size gate", e);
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
