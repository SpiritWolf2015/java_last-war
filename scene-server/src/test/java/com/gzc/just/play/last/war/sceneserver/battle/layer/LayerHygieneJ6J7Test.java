package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * J6 / J7 判据接线的源码语义锁（G1S1 / G1S2 / R3S2 / R4S1 / J6S1 / J7S1）。
 *
 * <p>CI 全量扫描由 check_layer_hygiene.py 承担，本测试只锁源码形态，防止判据被改空。
 */
@DisplayName("J6 / J7 判据接线（G1S1 / G1S2 / R3S2 / R4S1 / J6S1 / J7S1）")
class LayerHygieneJ6J7Test {

    private static final String GATE = "scripts/ci/check_layer_hygiene.py";

    @Test
    @DisplayName("G1S1 门禁 SHALL 含 J6 / J7 判据与真红自测")
    void selfTestLocksJ6J7_G1S1() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("def entity_types("),
            "G1S1 实体类型集合 SHALL 由身份契约声明推导（真红：删函数 SHALL FAIL）");
        assertTrue(gate.contains("def entity_setter_names("),
            "G1S1 setter 名 SHALL 由实体字段名按 Lombok 规则推导（真红：删函数 SHALL FAIL）");
        assertTrue(gate.contains("violations[rel].add(\"J6\")"),
            "R4S1 / J6S1 实体间对象引用 SHALL 被 J6 拦下（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("violations[rel].add(\"J7\")"),
            "R3S2 / J7S1 业务侧直接写实体 SHALL 被 J7 拦下（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("J6_ENTITY_FIELD_TRUE_RED"),
            "G1S1 自测 SHALL 含 J6 真红断言");
        assertTrue(gate.contains("J7_SERVICE_SETTER_TRUE_RED"),
            "G1S1 自测 SHALL 含 J7 真红断言");
        assertTrue(gate.contains("J6_J7_SKELETON_GREEN"),
            "G1S1 自测 SHALL 锁定骨架阶段不误报存量");
        assertTrue(gate.contains("J7_STATIC_UTILS_NOT_ENTITY_WRITE"),
            "G1S1 自测 SHALL 锁定 *Utils 静态工具调用不计入 J7");
    }

    @Test
    @DisplayName("G1S2 J6 / J7 SHALL 为纯全量硬门禁，无基线豁免（J9 独立基线）")
    void noAllowlistForJ6J7_G1S2() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("soft = rules & {\"J5\", \"J9\"}"),
            "G1S2 只有 J5 / J9 存量基线 SHALL 可放行，J6 / J7 SHALL NOT 有豁免分支");
        assertTrue(gate.contains("hard = rules - soft"),
            "G1S2 J6 / J7 等硬判据 SHALL 直接阻断（真红：把 J6 加进软判据集合 SHALL FAIL）");
        assertTrue(gate.contains("J7_DAO_WRITER_GREEN"),
            "G1S2 dao 层具名更新入口 SHALL 不被 J7 误报");
        assertTrue(gate.contains("J6_ID_FIELD_GREEN"),
            "G1S2 改为主键后 SHALL 恢复绿灯");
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
