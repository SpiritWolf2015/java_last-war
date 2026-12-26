package com.gzc.just.play.last.war.common.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 进程级四层调用级单向与类 DB 访问模式的源码语义锁。
 *
 * <p>对应 change {@code enforce-process-layer-crud-access} 的 S6 Scenario：
 * 锁定 P1~P4 判据、装配期例外、框架命令通道例外、只减不增基线与第 15 步执行点。
 * 真红验证：删掉脚本任一判据或回添违规代码，本测试与第 15 步 SHALL 同时 FAIL。
 */
@DisplayName("进程级四层调用级单向与类 DB 访问模式：源码语义锁")
class ProcessLayerAccessContractTest {

    private static final String GATE = "scripts/ci/check_process_layer_access.py";
    private static final String ALLOWLIST = "scripts/ci/process_layer_access_allowlist.txt";
    private static final String CHECK_ALL = "scripts/ci/check_all.py";
    private static final String CONFIG = "openspec/config.yaml";
    private static final String REVIEW = ".codebuddy/workflows/change-review.js";
    private static final String RULE_DOC = ".codebuddy/rules/BattleSession拆分开发规则.md";

    /** S6：四类判据与装配期例外 SHALL 在脚本中逐项可判定。 */
    @Test
    @DisplayName("S6 P1~P4 判据与装配期例外 SHALL 齐备")
    void s6FourJudgesAndAssemblyExceptionShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("P1") && gate.contains("P2") && gate.contains("P3")
            && gate.contains("P4"), "P1~P4 四类判据 SHALL 齐备");
        assertTrue(gate.contains("ASSEMBLY_CALLS"), "装配期构造与注入 SHALL 按 D1 排除");
        assertTrue(gate.contains("FRAMEWORK_INBOX_OWNER") && gate.contains("FRAMEWORK_INBOX_METHODS"),
            "框架命令通道骨架 SHALL 有唯一具名例外，SHALL NOT 扩成可扩充豁免清单");
        assertTrue(gate.contains("LOMBOK_RE") && gate.contains("FUNCTIONAL_TYPES")
            && gate.contains("STATE_MUTATORS"), "贫血 / 函数式参数 / 状态变更判据 SHALL 齐备");
        assertTrue(gate.contains("--self-test"), "脚本 SHALL 提供具名真红自测");
    }

    /** S6：真红自测用例 SHALL 覆盖四类判据与基线一致性。 */
    @Test
    @DisplayName("S6 具名真红 SHALL 覆盖四类判据与基线形态")
    void s6NamedTrueRedCasesShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        String[] cases = {"_TRUE_RED", "_GREEN", "ALLOWLIST_GREEN", "UNDECLARED_TRUE_RED",
            "CALLS_INCREASE_TRUE_RED", "STALE_TRUE_RED", "JUDGE_MISMATCH_TRUE_RED"};
        for (int i = 0; i < cases.length; i++) {
            assertTrue(gate.contains(cases[i]), "真红 / 绿色用例 SHALL 保留：" + cases[i]);
        }
        String checkAll = readRepo(CHECK_ALL);
        assertTrue(checkAll.contains("[15/15] process-layer access"),
            "check_all.py SHALL 有第 15 步执行点");
        assertEquals(1, countOf(checkAll, "[15/15]"), "第 15 步 SHALL 唯一");
    }

    /** S6：基线 SHALL 只减不增、judge 合法且每条有理由。 */
    @Test
    @DisplayName("S6 存量基线 SHALL 只减不增且形态固定")
    void s6AllowlistShallStayShrinkOnly() throws IOException {
        String allowlist = readRepo(ALLOWLIST);
        int entries = 0;
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\|");
            assertEquals(4, parts.length, "基线条目 SHALL 为 4 字段：" + line);
            assertTrue(parts[1].equals("P1") || parts[1].equals("P2")
                || parts[1].equals("P3") || parts[1].equals("P4"), "judge SHALL 为 P1~P4：" + line);
            assertTrue(parts[2].matches("\\d+"), "calls SHALL 为数字：" + line);
            assertFalse(parts[3].isEmpty(), "reason SHALL NOT 为空：" + line);
            entries++;
        }
        assertTrue(entries <= 4, "基线 SHALL 只减不增，实测 " + entries + " 条");
    }

    /** S6：执行点 SHALL 挂到 config / workflow / 规则文档，SHALL NOT 只留在脚本里。 */
    @Test
    @DisplayName("S6 执行点 SHALL 挂到产物注入与评审维度")
    void s6EnforcementPointsShallBeInjected() throws IOException {
        assertTrue(readRepo(CONFIG).contains("check_process_layer_access.py"),
            "openspec/config.yaml SHALL 注入判据规则");
        assertTrue(readRepo(REVIEW).contains("process-layer-access"),
            "change-review.js SHALL 有 process-layer-access 评审维度");
        assertTrue(readRepo(RULE_DOC).contains("调用级单向"),
            "规则 4.2 SHALL 记载调用级单向与类 DB 访问模式");
    }

    private static int countOf(String source, String token) {
        int count = 0;
        int idx = 0;
        while ((idx = source.indexOf(token, idx)) >= 0) {
            count++;
            idx += token.length();
        }
        return count;
    }

    /** 读仓库内文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static String readRepo(String pathFromRepoRoot) throws IOException {
        Path direct = Path.of(pathFromRepoRoot);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        Path fromModule = Path.of("..").resolve(pathFromRepoRoot);
        if (Files.exists(fromModule)) {
            return Files.readString(fromModule, StandardCharsets.UTF_8);
        }
        throw new IOException("Source not found: " + pathFromRepoRoot);
    }
}
