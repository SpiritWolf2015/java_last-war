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
 * <p>CI 全量扫描由 check_layer_hygiene.py 承担，本测试只锁源码形态、无基线的纯全量硬门禁
 * 与五处执行点，防止判据被改空；在旧的（有 J8 基线）行为上 SHALL NOT 通过。</p>
 */
@DisplayName("J8 纯全量硬门禁接线（源码语义锁）")
class LayerHygieneContractTest {

    private static final String GATE = "scripts/ci/check_layer_hygiene.py";

    private static final String REMOVED_BASELINE = "scripts/ci/utils_hygiene_allowlist.txt";

    @Test
    @DisplayName("门禁 SHALL 含 J8 判据与具名真红自测")
    void selfTestLocksJ8() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("violations[rel].add(\"J8\")"),
            "J8 业务 Utils SHALL 被门禁拦下（真红：删掉该行 SHALL FAIL）");
        assertTrue(gate.contains("J8_BUSINESS_UTILS_TRUE_RED"), "自测 SHALL 含业务 Utils 真红");
        assertTrue(gate.contains("J8_GENERIC_UTILS_GREEN"), "自测 SHALL 锁定通用工具类放行");
        assertTrue(gate.contains("J8_PURE_GATE_TRUE_RED"),
            "自测 SHALL 锁定纯全量硬门禁直接阻断（真红：删掉该 CASE SHALL FAIL）");
        assertTrue(gate.contains("J8_J7_COMBO_TRUE_RED"), "自测 SHALL 锁定 J7+J8 组合违规直接阻断");
        assertTrue(gate.contains("J8_EVALUATE_HAS_NO_BASELINE_PARAM"),
            "自测 SHALL 锁定 evaluate 无基线参数");
        assertTrue(gate.contains("J8_GATE_HAS_NO_BASELINE_LOAD"),
            "自测 SHALL 锁定门禁无基线加载入口");
    }

    @Test
    @DisplayName("J8 SHALL 为纯全量硬门禁：无基线文件、无销项分支")
    void j8GateHasNoBaseline() throws IOException {
        String gate = readRepo(GATE);
        assertFalse(gate.contains("utils_hygiene_allowlist"),
            "门禁 SHALL NOT 读取 J8 基线（真红：恢复基线读取 SHALL FAIL）");
        assertFalse(gate.contains("generate-utils-allowlist"),
            "门禁 SHALL NOT 提供基线生成分支（真红：恢复生成参数 SHALL FAIL）");
        assertFalse(gate.contains("UTILS_ALLOWLIST_NAME"),
            "门禁 SHALL NOT 声明 J8 基线常量（真红：恢复常量 SHALL FAIL）");
        assertFalse(gate.contains("J8_STALE_TRUE_RED"),
            "自测 SHALL NOT 再锁定 J8 STALE 销项（真红：恢复销项自测 SHALL FAIL）");
        assertFalse(gate.contains("J8_CHANGED_TRUE_RED"),
            "自测 SHALL NOT 再锁定 J8 CHANGED 阻断（真红：恢复基线自测 SHALL FAIL）");
        assertFalse(repoFileExists(REMOVED_BASELINE),
            "J8 存量基线文件 SHALL 已删除（真红：恢复文件 SHALL FAIL）");
    }

    @Test
    @DisplayName("架构原则检查项 19 SHALL 含 J8 纯全量硬门禁")
    void architectureChecklistCoversJ8() throws IOException {
        String principles = readRepo("openspec/architecture-principles.md");
        assertTrue(principles.contains("J8"),
            "检查项 19 SHALL 覆盖 J8（真红：删掉 J8 字样 SHALL FAIL）");
        assertTrue(principles.contains("J8 为纯全量硬门禁"),
            "检查项 19 SHALL 锁定 J8 无基线豁免（真红：删掉纯全量硬门禁表述 SHALL FAIL）");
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

    /** 判断仓库内文件是否存在，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static boolean repoFileExists(String pathFromRepoRoot) {
        return Files.exists(Path.of(pathFromRepoRoot))
            || Files.exists(Path.of("..").resolve(pathFromRepoRoot));
    }
}
