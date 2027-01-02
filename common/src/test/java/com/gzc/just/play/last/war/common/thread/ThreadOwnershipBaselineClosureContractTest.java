package com.gzc.just.play.last.war.common.thread;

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
 * 线程归属基线治理收口的源码语义锁。
 *
 * <p>锁定 change close-thread-ownership-baseline-governance 的 S1（收口时 32 条全部按框架合法边界登记）、
 * S2（门禁判据与其余基线保持只减不增形态）。
 */
@DisplayName("线程归属基线治理收口：源码语义锁")
class ThreadOwnershipBaselineClosureContractTest {

    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";
    private static final String DI_GATE = "scripts/ci/check_di_contract_coverage.py";
    private static final String CROSS_SCOPE_GATE = "scripts/ci/check_cross_scope_dependency.py";
    private static final String RULE_DOC = ".codebuddy/rules/线程归属与零额外加锁规则.md";

    private static final String FRAMEWORK_REASON = "框架自身线程模型 / 跨线程命令队列（合法跨线程边界）";
    private static final String LEGACY_BUSINESS_REASON = "存量业务态并发保护（登记基线，留后续逐批销项）";
    private static final String LEGACY_REGISTRY_REASON = "进程级注册表 / 全局单例（跨线程共享，待逐批销项）";

    @Test
    @DisplayName("S1 16 条基线 SHALL 全部按框架合法边界登记")
    void s1_allBaselineEntriesShallBeFrameworkBoundaries() throws IOException {
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains(LEGACY_BUSINESS_REASON),
            "旧可销项 reason SHALL 零命中（真红：恢复旧 reason SHALL FAIL）");
        assertFalse(allowlist.contains(LEGACY_REGISTRY_REASON),
            "旧注册表 reason SHALL 零命中");
        int entries = 0;
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\|");
            assertEquals(4, parts.length, "基线条目 SHALL 为 4 字段：" + line);
            assertTrue(parts[1].equals("process") || parts[1].equals("tcpsession")
                || parts[1].equals("battle"), "scope SHALL 为三作用域之一：" + line);
            assertEquals(FRAMEWORK_REASON, parts[3],
                "每条 reason SHALL 为规则 3 第 1 类框架合法边界：" + parts[0]);
            assertFalse(parts[2].isEmpty(), "allowed_apis SHALL NOT 为空：" + parts[0]);
            entries++;
        }
        assertEquals(16, entries, "线程归属基线 SHALL 为 16 条");
        assertTrue(readRepo(RULE_DOC).contains("现状收口（2026-12-26"),
            "规则 §7 SHALL 追加现状小节");
        assertTrue(readRepo(RULE_DOC).contains("框架线程模型收敛收口"),
            "规则 §7 SHALL 登记 16 条框架边界收敛收口结论（真红：删掉新小节 SHALL FAIL）");
    }

    @Test
    @DisplayName("S2 门禁判据与其余基线 SHALL 保持只减不增形态")
    void s2_gatesAndCountsShallStayIntact() throws IOException {
        String gate = readRepo(OWNERSHIP_GATE);
        assertTrue(gate.contains("UNDECLARED_API"), "未登记并发 API SHALL 被拦下");
        assertTrue(gate.contains("\"STALE "), "STALE 强制销项判据 SHALL 保留");
        assertTrue(gate.contains("CONTRACT_SCOPE_CHANGED"), "契约作用域变更判据 SHALL 保留");
        assertTrue(readRepo(DI_GATE).contains("no-new-of-in-battle-layer"),
            "DI 覆盖率门禁判据 SHALL 保留");
        assertTrue(readRepo(CROSS_SCOPE_GATE).contains("UNDECLARED_CROSS_SCOPE_TARGET"),
            "跨作用域依赖门禁判据 SHALL 保留");
        assertFalse(readRepo(SCOPE_ALLOWLIST).contains("BattleService|"),
            "BattleService 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(readRepo(DISPATCH_ALLOWLIST), 8, "投递基线",
            "|cross-thread|", "|framework|");
        assertEqualsCount(readRepo(OWNERSHIP_ALLOWLIST), 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    private static void assertEqualsCount(String allowlist, int expected, String label, String... markers) {
        long count = 0;
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().startsWith("#")) {
                continue;
            }
            for (int j = 0; j < markers.length; j++) {
                if (line.contains(markers[j])) {
                    count++;
                    break;
                }
            }
        }
        assertEquals(expected, count, label + " SHALL 为 " + expected + " 条");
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
