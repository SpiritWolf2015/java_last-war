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
 * 三族交叉 pojo 所有权门禁的源码语义锁（里程碑 {@code milestone-cross-family-pojo-ownership} / M1-1）。
 *
 * <p>锁定 X1~X3 判据、族判定、只减不增基线形态与第 17 步执行点。
 * 真红验证：删掉脚本任一判据或回添违规代码，本测试与第 17 步 SHALL 同时 FAIL。
 */
@DisplayName("三族交叉 pojo 所有权：源码语义锁")
class CrossFamilyPojoAccessContractTest {

    private static final String GATE = "scripts/ci/check_cross_family_pojo_access.py";

    private static final String ALLOWLIST = "scripts/ci/cross_family_pojo_access_allowlist.txt";

    private static final String CHECK_ALL = "scripts/ci/check_all.py";

    private static final String CONFIG = "openspec/config.yaml";

    private static final String REVIEW = ".codebuddy/workflows/change-review.js";

    private static final String RULE_DOC = ".codebuddy/rules/BattleSession拆分开发规则.md";

    /** S11：三类判据与族判定 SHALL 在脚本中逐项可判定。 */
    @Test
    @DisplayName("S11 X1~X3 判据与族判定 SHALL 齐备")
    void s11ThreeJudgesAndFamilyShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("X1") && gate.contains("X2") && gate.contains("X3"),
            "X1~X3 三类判据 SHALL 齐备");
        assertTrue(gate.contains("family_of") && gate.contains("STATE_MUTATORS"),
            "族判定与状态变更判据 SHALL 齐备");
        assertTrue(gate.contains("InBattlePojo") && gate.contains("ProcessPojo")
            && gate.contains("TcpSessionPojo"), "三族 pojo 契约 SHALL 全部纳入判定面");
        assertTrue(gate.contains("--self-test"), "脚本 SHALL 提供具名真红自测");
    }

    /** S11：具名真红自测用例 SHALL 覆盖三类判据与基线一致性。 */
    @Test
    @DisplayName("S11 具名真红 SHALL 覆盖三类判据与基线形态")
    void s11NamedTrueRedCasesShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        String[] cases = {"X1_TRUE_RED", "X1_GREEN", "X1_CROSS_TRUE_RED",
            "X1_SAME_FAMILY_GREEN", "X1_PRIVATE_GREEN", "X1_ENUM_RETURN_GREEN",
            "X2_TRUE_RED", "X2_GREEN",
            "X2_LOCAL_DECL_GREEN", "X2_LOCAL_MUT_TRUE_RED", "X2_FIELD_TRUE_RED",
            "X2_NEW_TRUE_RED", "X2_ENUM_FIELD_GREEN", "X2_SAME_NAME_NON_POJO_GREEN",
            "X2_IMPORTED_POJO_FIELD_TRUE_RED",
            "X3_TRUE_RED", "X3_GREEN", "X3_NEW_TRUE_RED",
            "X3_UNKNOWN_METHOD_GREEN", "X3_KNOWN_METHOD_TRUE_RED", "DAO_OWNS_POJO_GREEN",
            "ALLOWLIST_GREEN", "UNDECLARED_TRUE_RED", "CALLS_INCREASE_TRUE_RED",
            "STALE_TRUE_RED", "JUDGE_MISMATCH_TRUE_RED"};
        for (int i = 0; i < cases.length; i++) {
            assertTrue(gate.contains(cases[i]), "真红 / 绿色用例 SHALL 保留：" + cases[i]);
        }
        assertTrue(gate.contains("depth <= 1") && gate.contains("depth +="),
            "X2 SHALL 按花括号深度区分类级字段与局部只读数据流（M1-3 D1）");
        assertTrue(gate.contains("resolves_to") && gate.contains("enum_pojos"),
            "X2 类级字段 SHALL 按 FQN 解析并豁免 enum（M1-3b D1）");
        String checkAll = readRepo(CHECK_ALL);
        assertTrue(checkAll.contains("[17/18] cross-family pojo access"),
            "check_all.py SHALL 有第 17 步执行点");
        assertEquals(1, countOf(checkAll, "[17/18]"), "第 17 步 SHALL 唯一");
    }

    /** S11：存量基线 SHALL 只减不增、judge 合法且每条有理由。 */
    @Test
    @DisplayName("S11 存量基线 SHALL 只减不增且形态固定")
    void s11AllowlistShallStayShrinkOnly() throws IOException {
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
            assertTrue(parts[1].equals("X1") || parts[1].equals("X2") || parts[1].equals("X3"),
                "judge SHALL 为 X1~X3：" + line);
            assertTrue(parts[2].matches("\\d+"), "calls SHALL 为数字：" + line);
            assertFalse(parts[3].isEmpty(), "reason SHALL NOT 为空：" + line);
            entries++;
        }
        assertTrue(entries <= 140, "基线 SHALL 只减不增，实测 " + entries + " 条");
    }

    /** S11：执行点 SHALL 挂到 config / workflow / 规则文档，SHALL NOT 只留在脚本里。 */
    @Test
    @DisplayName("S11 执行点 SHALL 挂到产物注入与评审维度")
    void s11EnforcementPointsShallBeInjected() throws IOException {
        assertTrue(readRepo(CONFIG).contains("check_cross_family_pojo_access.py"),
            "openspec/config.yaml SHALL 注入判据规则");
        assertTrue(readRepo(REVIEW).contains("cross-family-pojo-access"),
            "change-review.js SHALL 有 cross-family-pojo-access 评审维度");
        assertTrue(readRepo(RULE_DOC).contains("三族交叉 pojo 所有权"),
            "规则 4.2.3 SHALL 记载三族交叉 pojo 所有权");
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
