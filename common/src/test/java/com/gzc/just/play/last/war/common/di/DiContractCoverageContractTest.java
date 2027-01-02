package com.gzc.just.play.last.war.common.di;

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
import org.junit.jupiter.api.io.TempDir;

/**
 * DI 构造对象三层契约覆盖率门禁的接入与判据验收。
 *
 * <p>静态部分锁定门禁已挂进 check_all.py 且判据齐全；动态部分在临时迷你仓库里
 * 真实执行脚本，验证「未声明契约被拦 / 声明契约放行 / 作用域错配被拦」三项真红。
 */
@DisplayName("DI 构造对象契约覆盖率：门禁接入与真红")
class DiContractCoverageContractTest {

    private static final String GATE = "scripts/ci/check_di_contract_coverage.py";

    private static final String ALLOWLIST = "scripts/ci/di_contract_allowlist.txt";

    private static final String ENTRY = "scripts/ci/check_all.py";

    /** S1：门禁 SHALL 作为静态扫描步接入统一入口，且 12 步编号一致。 */
    @Test
    @DisplayName("S1 门禁脚本 SHALL 接入 check_all.py")
    void scenarioS1_gateIsWiredIntoCheckAll() {
        String entry = read(ENTRY);
        assertTrue(entry.contains("check_di_contract_coverage.py"), "gate script must be referenced");
        assertTrue(entry.contains("[4/20] di-contract coverage"), "gate must be step 4 of 18");
        assertTrue(entry.contains("[9/20] layer contract gate tests"), "step count must be 18");
        assertTrue(entry.contains("[10/20] docs information architecture"),
            "docs gate must be step 10 of 18");
        assertTrue(entry.contains("[12/20] java size"), "java size gate must be step 12 of 18");
        assertTrue(entry.contains("--enforce-no-new"),
            "S1 no-new-of-in-battle-layer SHALL be enforced as a hard gate in step 4");
        assertFalse(entry.contains("[9/9]"), "legacy 9-step numbering must be gone");
        assertFalse(entry.contains("/11]"), "legacy 11-step numbering must be gone");
    }

    /** S2：判据 SHALL 含 ratchet、STALE 销项、作用域匹配与装配类豁免。 */
    @Test
    @DisplayName("S2 门禁判据 SHALL 覆盖增量、豁免与销项")
    void scenarioS2_gateKeepsFullJudgement() {
        String gate = read(GATE);
        assertTrue(gate.contains("origin/main"), "ratchet baseline must be origin/main");
        assertTrue(gate.contains("STALE"), "allowlist stale detection must exist");
        assertTrue(gate.contains("scope-mismatch"), "scope matching must be checked");
        assertTrue(gate.contains("ASSEMBLY_NAME_MARKERS"), "assembly classes must be exempted");
        assertTrue(gate.contains("scope_for_constructed_type"),
            "S2 装配类 new 的构造点 SHALL 以声明的契约族反推作用域（真红：改回纯包路径 SHALL FAIL）");
        assertTrue(gate.contains("contract_families(type_path)"),
            "S2 作用域 SHALL 优先取被构造类型的契约族，路径仅作兜底");
        assertTrue(gate.contains("ratchetFrom") || gate.contains("changed_java_files"),
            "incremental changed-file detection must exist");
        String allowlist = read(ALLOWLIST);
        assertTrue(allowlist.contains("STALE"), "allowlist header must document stale eviction");
        long entries = allowlist.lines().filter(line -> !line.isBlank()
            && !line.stripLeading().startsWith("#")).count();
        assertTrue(entries <= 57, "allowlist SHALL only shrink via STALE eviction, never grow "
            + "beyond the measured legacy set");
    }

    /** S3：真实仓库上执行门禁 SHALL 零违规、零 stale。 */
    @Test
    @DisplayName("S3 当前仓库 SHALL 通过门禁")
    void scenarioS3_repositoryPassesTheGate() {
        RunResult result = runGate(repoRoot());
        assertEquals(0, result.exitCode, "gate output: " + result.output);
        assertTrue(result.output.contains("violations=0 stale=0"), "gate output: " + result.output);
    }

    /** S4：迷你仓库里未声明契约的 DI 构造对象 SHALL 被拦（真红）。 */
    @Test
    @DisplayName("S4 未声明契约的 DI 构造对象 SHALL 失败")
    void scenarioS4_missingContractIsRejected(@TempDir Path tempDir) throws IOException {
        writeMiniRepository(tempDir, "");
        RunResult result = runGate(tempDir);
        assertEquals(1, result.exitCode, "undeclared DI object must fail: " + result.output);
        assertTrue(result.output.contains("MISSING"), "gate output: " + result.output);
    }

    /** S5：补上进程级契约后 SHALL 放行。 */
    @Test
    @DisplayName("S5 声明进程级契约后 SHALL 通过")
    void scenarioS5_processContractIsAccepted(@TempDir Path tempDir) throws IOException {
        writeMiniRepository(tempDir, "implements ProcessService ");
        RunResult result = runGate(tempDir);
        assertEquals(0, result.exitCode, "declared DI object must pass: " + result.output);
    }

    /** S6：进程级构造点实现战斗级契约 SHALL 因作用域错配被拦（真红）。 */
    @Test
    @DisplayName("S6 契约作用域错配 SHALL 失败")
    void scenarioS6_scopeMismatchIsRejected(@TempDir Path tempDir) throws IOException {
        writeMiniRepository(tempDir, "implements InBattleService ");
        RunResult result = runGate(tempDir);
        assertEquals(1, result.exitCode, "scope mismatch must fail: " + result.output);
        assertTrue(result.output.contains("scope-mismatch"), "gate output: " + result.output);
    }

    /** 造一个最小 DI 图：@Provides 返回 DemoService，其声明形态由参数控制。 */
    private static void writeMiniRepository(Path root, String serviceDeclaration) throws IOException {
        Path dir = root.resolve("demo/src/main/java/demo");
        Files.createDirectories(dir);
        String module = "package demo;\n"
            + "public class DemoModule {\n"
            + "    @Provides\n"
            + "    static DemoService provideDemoService() {\n"
            + "        return null;\n"
            + "    }\n"
            + "}\n";
        String service = "package demo;\n"
            + "public class DemoService " + serviceDeclaration + "{\n"
            + "}\n";
        Files.writeString(dir.resolve("DemoModule.java"), module, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("DemoService.java"), service, StandardCharsets.UTF_8);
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

    /** 以指定仓库根真实执行门禁脚本。 */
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
            throw new IllegalStateException("Failed to run DI contract gate", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running DI contract gate", e);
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
