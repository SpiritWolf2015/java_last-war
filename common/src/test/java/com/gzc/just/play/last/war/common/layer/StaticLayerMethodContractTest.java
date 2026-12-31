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
 * 四层类禁 static 方法门禁的源码语义锁（里程碑 eliminate-static-layer-methods）。
 *
 * <p>锁定九类契约判定面、只减不增基线形态、具名真红与第 19 步执行点。
 * 真红验证：删掉脚本判据或回添未登记静态函数，本测试与第 19 步 SHALL 同时 FAIL。
 */
@DisplayName("四层类禁 static 方法：源码语义锁")
class StaticLayerMethodContractTest {

    private static final String GATE = "scripts/ci/check_static_layer_methods.py";
    private static final String ALLOWLIST = "scripts/ci/static_layer_methods_allowlist.txt";
    private static final String CHECK_ALL = "scripts/ci/check_all.py";
    private static final String CONFIG = "openspec/config.yaml";
    private static final String REVIEW = ".codebuddy/workflows/change-review.js";
    private static final String RULE_DOC = ".codebuddy/rules/BattleSession拆分开发规则.md";

    /** S1：九类契约与 static 方法判据 SHALL 在脚本中逐项可判定。 */
    @Test
    @DisplayName("S1 九类契约与 static 方法判据 SHALL 齐备")
    void s1NineFamiliesAndStaticMethodShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        String[] layers = {"InBattleController", "InBattleService", "InBattleDao",
            "ProcessController", "ProcessService", "ProcessDao",
            "TcpSessionController", "TcpSessionService", "TcpSessionDao"};
        for (int i = 0; i < layers.length; i++) {
            assertTrue(gate.contains(layers[i]), "契约族 SHALL 纳入判定面：" + layers[i]);
        }
        assertTrue(gate.contains("STATIC_METHOD_RE") && gate.contains("UNDECLARED_STATIC_METHODS"),
            "static 方法检出与未登记阻断 SHALL 齐备");
        assertTrue(gate.contains("--self-test"), "脚本 SHALL 提供具名真红自测");
    }

    /** S1：具名真红自测用例 SHALL 覆盖检出、未登记、增加与销项。 */
    @Test
    @DisplayName("S1 具名真红 SHALL 覆盖 static 方法与基线形态")
    void s1NamedTrueRedCasesShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        String[] cases = {"STATIC_CAPTURED", "NON_LAYER_EXCLUDED", "UNDECLARED_TRUE_RED",
            "ALLOWLIST_GREEN", "INCREASE_TRUE_RED", "STALE_COUNTS_TRUE_RED",
            "STALE_TRUE_RED", "POJO_OUT_OF_SCOPE", "NINE_LAYERS"};
        for (int i = 0; i < cases.length; i++) {
            assertTrue(gate.contains(cases[i]), "真红 / 绿色用例 SHALL 保留：" + cases[i]);
        }
        String checkAll = readRepo(CHECK_ALL);
        assertTrue(checkAll.contains("[19/19] static layer methods"),
            "check_all.py SHALL 有第 19 步执行点");
        assertEquals(1, countOf(checkAll, "[19/19]"), "第 19 步 SHALL 唯一");
    }

    /** S1：存量基线 SHALL 只减不增、三字段且每条有理由。 */
    @Test
    @DisplayName("S1 存量基线 SHALL 只减不增且形态固定")
    void s1AllowlistShallStayShrinkOnly() throws IOException {
        String allowlist = readRepo(ALLOWLIST);
        int entries = 0;
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\|");
            assertEquals(3, parts.length, "基线条目 SHALL 为 3 字段：" + line);
            assertTrue(parts[1].trim().matches("\\d+"), "方法数 SHALL 为数字：" + line);
            assertFalse(parts[2].isEmpty(), "reason SHALL NOT 为空：" + line);
            entries++;
        }
        assertTrue(entries <= 88, "基线 SHALL 只减不增，实测 " + entries + " 条");
    }

    /** S1：执行点 SHALL 挂到 config / workflow / 规则文档，SHALL NOT 只留在脚本里。 */
    @Test
    @DisplayName("S1 执行点 SHALL 挂到产物注入与评审维度")
    void s1EnforcementPointsShallBeInjected() throws IOException {
        assertTrue(readRepo(CONFIG).contains("check_static_layer_methods.py"),
            "openspec/config.yaml SHALL 注入判据规则");
        assertTrue(readRepo(REVIEW).contains("no-static-layer-methods"),
            "change-review.js SHALL 有 no-static-layer-methods 评审维度");
        assertTrue(readRepo(RULE_DOC).contains("static 方法"),
            "BattleSession拆分开发规则.md SHALL 记载四层禁 static 方法");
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
