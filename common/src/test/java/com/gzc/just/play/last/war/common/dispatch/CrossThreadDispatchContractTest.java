package com.gzc.just.play.last.war.common.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * 跨线程投递门禁的接入与判据验收。
 *
 * <p>静态部分锁定门禁已挂进 check_all.py 第 13 步、产物注入与评审维度存在、判据形态齐全；
 * 动态部分在真实仓库上全量执行一次门禁，确认零违规。
 */
@DisplayName("跨线程投递仅边界：门禁接入与判据")
class CrossThreadDispatchContractTest {

    private static final String GATE = "scripts/ci/check_cross_thread_dispatch.py";

    private static final String ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";

    private static final String ENTRY = "scripts/ci/check_all.py";

    /** S1：门禁 SHALL 作为第 13 步接入统一入口，并挂到产物注入与评审维度。 */
    @Test
    @DisplayName("S1 门禁 SHALL 接入 check_all.py 第 13 步与评审执行点")
    void scenarioS1_gateIsWiredIntoCheckAll() {
        String entry = read(ENTRY);
        assertTrue(entry.contains("check_cross_thread_dispatch.py"), "gate script must be referenced");
        assertTrue(entry.contains("[13/14] cross-thread dispatch"), "gate must be step 13 of 14");
        assertTrue(entry.contains("str(dispatch_script), \"--root\", str(root)"),
            "gate must run with --root full scan");
        assertTrue(entry.contains("dispatch_script"), "check_all SHALL 校验门禁脚本存在");
        String config = read("openspec/config.yaml");
        assertTrue(config.contains("check_cross_thread_dispatch.py"),
            "openspec config SHALL inject the gate rule");
        String workflow = read(".codebuddy/workflows/change-review.js");
        assertTrue(workflow.contains("cross-thread-dispatch"),
            "change-review SHALL carry the dispatch review dimension");
    }

    /** S2：判据 SHALL 覆盖未登记 / 增量 / STALE 销项 / in-battle 上限与真红自测。 */
    @Test
    @DisplayName("S2 判据 SHALL 覆盖白名单、只减不增与真红自测")
    void scenarioS2_gateKeepsFullJudgement() {
        String gate = read(GATE);
        assertTrue(gate.contains("UNDECLARED_DISPATCH"), "undeclared dispatch must be blocked");
        assertTrue(gate.contains("CALLS_INCREASE"), "call count increase must be blocked");
        assertTrue(gate.contains("STALE"), "allowlist stale eviction must exist");
        assertTrue(gate.contains("NEW_IN_BATTLE_ENTRY"), "in-battle entries must be shrink-only");
        assertTrue(gate.contains("MAX_KNOWN_IN_BATTLE_ENTRIES"), "in-battle entry cap must exist");
        assertTrue(gate.contains("self_test"), "self-test true-red cases must exist");
        assertTrue(gate.contains("ORIGINS"), "thread-origin classification must exist");
        String allowlist = read(ALLOWLIST);
        assertTrue(allowlist.contains("只减不增"), "allowlist header must document shrink-only");
        assertFalse(allowlist.contains("|in-battle|"), "in-battle entries SHALL be fully evicted");
        assertTrue(allowlist.contains("|cross-thread|"), "cross-thread entries must be registered");
        assertTrue(gate.contains("MAX_KNOWN_IN_BATTLE_ENTRIES = 0"),
            "in-battle cap SHALL stay at zero after eviction");
    }

    /** S3：真实仓库上全量执行门禁 SHALL 零违规。 */
    @Test
    @DisplayName("S3 当前仓库 SHALL 通过门禁")
    void scenarioS3_repositoryPassesTheGate() {
        RunResult result = runGate(repoRoot());
        assertEquals(0, result.exitCode, "gate output: " + result.output);
        assertTrue(result.output.contains("violations=0"), "gate output: " + result.output);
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
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(repoRoot().toFile());
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return new RunResult(process.waitFor(), output);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to run cross-thread dispatch gate", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running cross-thread dispatch gate", e);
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
        throw new IllegalStateException("Repository root not found");
    }
}
