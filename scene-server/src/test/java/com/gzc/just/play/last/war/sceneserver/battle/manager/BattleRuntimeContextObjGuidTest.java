package com.gzc.just.play.last.war.sceneserver.battle.manager;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("BattleRuntimeContext：objguid 生成（高位 battleId + 低位序号）")
class BattleRuntimeContextObjGuidTest {

    /**
     * 2026-10-28 联调实测的 battleId：低 32 位 = 2151820810 > 2^31，
     * 直接用 {@code (battleId << 32)} 会落到 long 的符号位，objguid 全为负数。
     */
    private static final long SIGN_BIT_BATTLE_ID = 1793153183242L;

    @Test
    @DisplayName("battleId 低 32 位符号位置位时，生成的 objguid 仍必须为正")
    void objGuidShouldStayPositiveWhenBattleIdSignBitSet() {
        assertTrue((SIGN_BIT_BATTLE_ID & 0x80000000L) != 0L, "用例前提：该 battleId 命中符号位");

        BattleRuntimeContext ctx = new BattleRuntimeContext(SIGN_BIT_BATTLE_ID);
        for (int i = 0; i < 100; i++) {
            long guid = ctx.nextSummonObjGuid();
            assertTrue(guid > 0L, "objguid 必须为正（registerUnit 用 <=0 判定非法并丢弃），实际 " + guid);
        }
        for (int objIdx = 1; objIdx <= 20; objIdx++) {
            long guid = ctx.nextStaticNpcObjGuid(objIdx);
            assertTrue(guid > 0L, "静态建筑 objguid 必须为正，实际 " + guid);
        }
        assertTrue(ctx.nextUniqueEffectId() > 0L, "effectId 同样不应为负");
    }

    @Test
    @DisplayName("普通 battleId（低 32 位符号位未置位）行为不变：递增且与静态段不冲突")
    void objGuidShouldBeUniqueAndSegmented() {
        BattleRuntimeContext ctx = new BattleRuntimeContext(9401L);

        Set<Long> guids = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            long guid = ctx.nextSummonObjGuid();
            assertTrue(guid > 0L);
            assertTrue(guids.add(guid), "同一 battle 内 objguid 必须唯一，重复 " + guid);
        }
        // 静态段低 32 位恒 < 2^31，与动态段的 0x80000000|seq 天然分离
        for (int i = 0; i < 50; i++) {
            long guid = ctx.nextSummonObjGuid();
            assertTrue((guid & 0x80000000L) != 0L, "动态单位低 32 位应带 0x80000000 标记");
        }
        assertEquals(0L, ctx.nextStaticNpcObjGuid(0), "objIdx<=0 时返回 0（非法）");
        assertEquals(7L, BattleRuntimeContext.staticObjIdxOf(ctx.nextStaticNpcObjGuid(7)), "objIdx 可原样还原");
    }
}
