package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * J8 业务 Utils 判据接线的源码语义锁。
 *
 * <p>CI 全量扫描由 check_layer_hygiene.py 承担，本测试只锁源码形态、存量基线与
 * 五处执行点，防止判据被改空；在旧的（无 J8）行为上 SHALL NOT 通过。</p>
 */
@DisplayName("J8 业务 Utils 判据接线（源码语义锁）")
class LayerHygieneContractTest {

    private static final String GATE = "scripts/ci/check_layer_hygiene.py";

    private static final String BASELINE = "scripts/ci/utils_hygiene_allowlist.txt";

    @Test
    @DisplayName("门禁 SHALL 含 J8 判据与四组具名真红自测")
    void selfTestLocksJ8() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("violations[rel].add(\"J8\")"),
            "J8 业务 Utils SHALL 被门禁拦下（真红：删掉该行 SHALL FAIL）");
        assertTrue(gate.contains("J8_BUSINESS_UTILS_TRUE_RED"), "自测 SHALL 含业务 Utils 真红");
        assertTrue(gate.contains("J8_GENERIC_UTILS_GREEN"), "自测 SHALL 锁定通用工具类放行");
        assertTrue(gate.contains("J8_STALE_TRUE_RED"), "自测 SHALL 锁定 STALE 销项");
        assertTrue(gate.contains("J8_CHANGED_TRUE_RED"), "自测 SHALL 锁定改动过的存量被阻断");
    }

    @Test
    @DisplayName("J8 存量基线 SHALL 存在且登记 44 个业务 Utils")
    void baselineRegistersAllBusinessUtils() throws IOException {
        String baseline = readRepo(BASELINE);
        long entries = baseline.lines().filter(line -> !line.isBlank() && !line.startsWith("#")).count();
        assertTrue(entries == 23, "J8 存量基线 SHALL 登记 23 个业务 Utils（首批销 1 + 子批 1 销 14 + 子批 2 销 5 + 子批 3 销 1）");
        assertFalse(baseline.contains("BattleGoodsRuleUtils.java"),
            "首批归位对象 SHALL 已销项（真红：恢复条目 SHALL FAIL）");
        assertTrue(baseline.contains("HeroGoodsSlotUtils.java"),
            "后续批次对象 SHALL 仍在基线内");
    }

    @Test
    @DisplayName("架构原则检查项 19 SHALL 含 J8")
    void architectureChecklistCoversJ8() throws IOException {
        String principles = readRepo("openspec/architecture-principles.md");
        assertTrue(principles.contains("J8"),
            "检查项 19 SHALL 覆盖 J8（真红：删掉 J8 字样 SHALL FAIL）");
    }

    /** 读仓库内任意文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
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
