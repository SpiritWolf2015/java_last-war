package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * spec delta match-cadence-alignment 的 S1 / S2 语义锁。
 *
 * <p>真红破坏点：把 {@code CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS}
 * 改回 1000L 或 {@code MATCHING_INTERVAL_MILLIS} 改回 2000L 时本类 SHALL FAIL。</p>
 */
@DisplayName("activate-battle-full-chain S1/S2：匹配节拍对齐 C++ c_matcherDelay=100")
class MatchCadenceAlignmentTest {

    @Test
    @DisplayName("S1 匹配节拍常量 SHALL 为 100ms")
    void s1_matchCadenceConstantsShallBe100ms() {
        assertEquals(100L, CentralProcessGraphEntry.MATCHING_INTERVAL_MILLIS);
        assertEquals(100L, CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS);
    }

    @Test
    @DisplayName("S2 真红锚点：节拍回退到 1000/2000ms SHALL 被拒绝")
    void s2_redWhenCadenceRevertsToLegacyInterval() {
        assertEquals(100L, CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS,
            "破坏点：MATCH_MGR_UPDATE_INTERVAL_MILLIS 改回 1000L 时本断言 FAIL");
        assertNotEquals(2000L, CentralProcessGraphEntry.MATCHING_INTERVAL_MILLIS,
            "破坏点：MATCHING_INTERVAL_MILLIS 改回 2000L 时本断言 FAIL");
    }
}
