package com.gzc.just.play.last.war.common.di;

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
 * 三族 DI 单轨门禁的源码语义锁（里程碑 {@code milestone-process-tcpsession-single-track-di} / M2-1）。
 *
 * <p>锁定六类契约判定面、只减不增基线形态与第 18 步执行点。
 * 真红验证：删掉脚本判据或回添未登记构造边，本测试与第 18 步 SHALL 同时 FAIL。
 */
@DisplayName("三族 DI 单轨：源码语义锁")
class DiSingleTrackContractTest {

    private static final String GATE = "scripts/ci/check_di_single_track.py";
    private static final String ALLOWLIST = "scripts/ci/di_single_track_allowlist.txt";
    private static final String CHECK_ALL = "scripts/ci/check_all.py";
    private static final String CONFIG = "openspec/config.yaml";
    private static final String REVIEW = ".codebuddy/workflows/change-review.js";
    private static final String RULE_DOC = ".codebuddy/rules/禁止手写进程级单例.md";

    /** S12：六类契约与构造边判据 SHALL 在脚本中逐项可判定。 */
    @Test
    @DisplayName("S12 六类契约与构造边判据 SHALL 齐备")
    void s12SixFamiliesAndConstructEdgeShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        String[] layers = {"ProcessController", "ProcessService", "ProcessDao",
            "TcpSessionController", "TcpSessionService", "TcpSessionDao"};
        for (int i = 0; i < layers.length; i++) {
            assertTrue(gate.contains(layers[i]), "契约族 SHALL 纳入判定面：" + layers[i]);
        }
        assertTrue(gate.contains("NEW_EXPR_RE") && gate.contains("UNDECLARED_DI_NEW"),
            "构造边检出与未登记阻断 SHALL 齐备");
        assertTrue(gate.contains("--self-test"), "脚本 SHALL 提供具名真红自测");
    }

    /** S12：具名真红自测用例 SHALL 覆盖检出、族判定与基线一致性。 */
    @Test
    @DisplayName("S12 具名真红 SHALL 覆盖构造边与基线形态")
    void s12NamedTrueRedCasesShallBeDeclared() throws IOException {
        String gate = readRepo(GATE);
        String[] cases = {"NEW_CAPTURED", "SIX_FAMILIES", "ALLOWLIST_GREEN",
            "UNDECLARED_TRUE_RED", "STALE_TRUE_RED", "POJO_OUT_OF_SCOPE",
            "RUNTIME_OWNER_EXCLUDED_GREEN", "RUNTIME_OWNER_UNDECLARED_TRUE_RED",
            "NAMED_ASSEMBLY_FACTORY_GREEN", "RUNTIME_OWNER_LIMITED_GREEN",
            "NAMED_ASSEMBLY_FACTORY_LIMITED_GREEN"};
        for (int i = 0; i < cases.length; i++) {
            assertTrue(gate.contains(cases[i]), "真红 / 绿色用例 SHALL 保留：" + cases[i]);
        }
        String checkAll = readRepo(CHECK_ALL);
        assertTrue(checkAll.contains("[18/18] di single track"),
            "check_all.py SHALL 有第 18 步执行点");
        assertEquals(1, countOf(checkAll, "[18/18]"), "第 18 步 SHALL 唯一");
    }

    /** S12：存量基线 SHALL 只减不增、分类合法且每条有理由。 */
    @Test
    @DisplayName("S12 存量基线 SHALL 只减不增且形态固定")
    void s12AllowlistShallStayShrinkOnly() throws IOException {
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
            assertTrue(parts[2].equals("assembly") || parts[2].equals("runtime-owner"),
                "分类 SHALL 为 assembly / runtime-owner：" + line);
            assertFalse(parts[3].isEmpty(), "reason SHALL NOT 为空：" + line);
            entries++;
        }
        assertTrue(entries <= 201, "基线 SHALL 只减不增，实测 " + entries + " 条");
    }

    /** S12：运行期形态显式工厂 SHALL 只走有限具名例外，SHALL NOT 扩成豁免清单。 */
    @Test
    @DisplayName("S12 有限具名例外 SHALL 只减不增")
    void s12NamedAssemblyExceptionsShallBeLimited() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("NAMED_ASSEMBLY_FACTORIES"), "SHALL 有有限具名例外集合");
        assertTrue(gate.contains("frozenset"), "例外集合 SHALL 为不可变有限集合");
        assertEquals(4, countOf(gate, "DeploymentModeFactory.java"),
            "运行期形态工厂例外 SHALL 恰好 4 条且只减不增");
    }

    /** S19：具名承载者例外 SHALL 逐批论证增补并同步计数锁，未同步的追加 SHALL FAIL。 */
    @Test
    @DisplayName("S19 具名承载者例外 SHALL 有限且计数锁同步")
    void s19RuntimeOwnerExceptionsShallBeLimited() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("RUNTIME_OWNER_CREATIONS"), "SHALL 有具名承载者例外集合");
        int start = gate.indexOf("RUNTIME_OWNER_CREATIONS = frozenset({");
        int end = gate.indexOf("})", start + 1);
        assertTrue(start >= 0 && end > start, "例外集合 SHALL 为不可变有限集合");
        String block = gate.substring(start, end);
        assertEquals(22, countOf(block, "src/main/java/com/gzc/just/play/last/war/"),
            "具名承载者例外 SHALL 恰好 22 条；逐批增补 SHALL 同步本计数锁，封版后只减不增");
        assertTrue(readRepo(RULE_DOC).contains("RUNTIME_OWNER_CREATIONS"),
            "禁止手写进程级单例.md 6.1 SHALL 记载具名承载者例外集合");
    }

    /** S12：执行点 SHALL 挂到 config / workflow / 规则文档，SHALL NOT 只留在脚本里。 */
    @Test
    @DisplayName("S12 执行点 SHALL 挂到产物注入与评审维度")
    void s12EnforcementPointsShallBeInjected() throws IOException {
        assertTrue(readRepo(CONFIG).contains("check_di_single_track.py"),
            "openspec/config.yaml SHALL 注入判据规则");
        assertTrue(readRepo(REVIEW).contains("di-single-track"),
            "change-review.js SHALL 有 di-single-track 评审维度");
        assertTrue(readRepo(RULE_DOC).contains("三族 DI 单轨构造"),
            "禁止手写进程级单例.md 6.1 SHALL 记载三族 DI 单轨");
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
