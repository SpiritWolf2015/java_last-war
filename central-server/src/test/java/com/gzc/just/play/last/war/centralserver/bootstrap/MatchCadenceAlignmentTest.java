package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * spec delta match-cadence-alignment 的 S1 / S2 语义锁。
 *
 * <p>2026-11-27 后续订正：change register-central-battle-chain-residual-gaps 删除了 Java
 * 自造的 {@code ProcessMatchingTask} 与 {@code MATCHING_INTERVAL_MILLIS}，
 * 匹配判定只剩唯一的 {@code MATCH_MGR_UPDATE_INTERVAL_MILLIS}。</p>
 *
 * <p>真红破坏点：把 {@code CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS}
 * 改回 1000L 时本类 SHALL FAIL。</p>
 */
@DisplayName("activate-battle-full-chain S1/S2：匹配节拍对齐 C++ c_matcherDelay=100")
class MatchCadenceAlignmentTest {

    private static final String GRAPH_ENTRY =
        "src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/CentralProcessGraphEntry.java";

    @Test
    @DisplayName("S1 唯一的匹配判定节拍常量 SHALL 为 100ms")
    void s1_matchCadenceConstantsShallBe100ms() throws IOException {
        assertEquals(100L, CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS);
        assertFalse(read(GRAPH_ENTRY).contains("MATCHING_INTERVAL_MILLIS"),
            "自造队列常量 SHALL NOT 恢复（register-central-battle-chain-residual-gaps S3）");
    }

    @Test
    @DisplayName("S2 真红锚点：节拍回退到 1000ms SHALL 被拒绝")
    void s2_redWhenCadenceRevertsToLegacyInterval() {
        assertEquals(100L, CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS,
            "破坏点：MATCH_MGR_UPDATE_INTERVAL_MILLIS 改回 1000L 时本断言 FAIL");
    }

    private static String read(String rel) throws IOException {
        Path direct = Path.of(rel);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        return Files.readString(Path.of("central-server").resolve(rel), StandardCharsets.UTF_8);
    }
}
