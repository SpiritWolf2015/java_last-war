package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("BattleRuntimeContext：objguid / effectId 生成（对齐 C++ per-battle 序号）")
class BattleRuntimeContextObjGuidTest {

    /** 与 lastwar.battle.mini-battle-obj-num 默认值一致：必须大于静态 objIdx 最大值 111。 */
    private static final long MINI_BATTLE_OBJ_NUM = 112L;

    /**
     * 2026-10-28 联调实测的 battleId。旧实现用 {@code (battleId << 32)} 组装 objguid，
     * 该值低 32 位的 bit31 已置位，左移后落到 long 符号位，objguid 全为负数导致整个世界 units=0。
     * 新实现不再把 battleId 编进 objguid，因此该值与 ID 生成无关——保留它作为回归前提。
     */
    private static final long SIGN_BIT_BATTLE_ID = 1793153183242L;

    @Test
    @DisplayName("动态单位 objguid：战斗内递增，首个值 = MiniBattleObjNum + 1")
    void summonObjGuidShouldStartAboveMiniBattleObjNum() {
        BattleRuntimeContext ctx = new BattleRuntimeContext(SIGN_BIT_BATTLE_ID, MINI_BATTLE_OBJ_NUM);

        assertEquals(MINI_BATTLE_OBJ_NUM + 1, ctx.nextSummonObjGuid(), "首个动态 objguid 应为起点 + 1");
        assertEquals(MINI_BATTLE_OBJ_NUM + 2, ctx.nextSummonObjGuid());
        assertEquals(MINI_BATTLE_OBJ_NUM + 3, ctx.nextSummonObjGuid());
    }

    @Test
    @DisplayName("动态单位 objguid：同一战斗内唯一且恒为正")
    void summonObjGuidShouldBeUniqueAndPositiveInBattle() {
        BattleRuntimeContext ctx = new BattleRuntimeContext(9401L, MINI_BATTLE_OBJ_NUM);

        Set<Long> guids = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            long guid = ctx.nextSummonObjGuid();
            assertTrue(guid > 0L, "objguid 必须为正（registerUnit 用 <=0 判定非法并丢弃），实际 " + guid);
            assertTrue(guid > MINI_BATTLE_OBJ_NUM, "动态段必须整体高于起点，实际 " + guid);
            assertTrue(guids.add(guid), "同一 battle 内 objguid 必须唯一，重复 " + guid);
        }
    }

    @Test
    @DisplayName("静态建筑 objguid 就是配置的 objIdx（对齐 C++ AddNPC）；objIdx<=0 返回 0")
    void staticNpcObjGuidShouldEqualObjIdx() {
        BattleRuntimeContext ctx = new BattleRuntimeContext(9402L, MINI_BATTLE_OBJ_NUM);

        for (int objIdx = 1; objIdx <= 111; objIdx++) {
            assertEquals(objIdx, ctx.nextStaticNpcObjGuid(objIdx), "静态建筑 objguid 应等于 objIdx");
        }
        assertEquals(0L, ctx.nextStaticNpcObjGuid(0), "objIdx<=0 时返回 0（非法）");
        assertEquals(0L, ctx.nextStaticNpcObjGuid(-1));
    }

    @Test
    @DisplayName("两场战斗允许复用同一批 objguid（单位表是 per-battle 的，与 C++ 一致）")
    void twoBattlesMayReuseObjGuids() {
        BattleRuntimeContext first = new BattleRuntimeContext(9501L, MINI_BATTLE_OBJ_NUM);
        BattleRuntimeContext second = new BattleRuntimeContext(9502L, MINI_BATTLE_OBJ_NUM);

        assertEquals(first.nextSummonObjGuid(), second.nextSummonObjGuid(), "不同战斗的 objguid 允许相同");
        assertEquals(first.nextSummonObjGuid(), second.nextSummonObjGuid());
    }

    @Test
    @DisplayName("1000 图（objIdx 100~111）持续刷兵也不会与静态建筑撞号")
    void dynamicGuidShouldNotCollideWith1000MapStaticSegment() {
        BattleRuntimeContext ctx = new BattleRuntimeContext(9503L, MINI_BATTLE_OBJ_NUM);

        // 1000 图的静态建筑占 100~111
        for (int objIdx = 100; objIdx <= 111; objIdx++) {
            assertEquals(objIdx, ctx.nextStaticNpcObjGuid(objIdx));
        }
        // 连续刷 500 只兵，任何一个动态 objguid 都不应落进静态段
        for (int i = 0; i < 500; i++) {
            long guid = ctx.nextSummonObjGuid();
            assertFalse(guid >= 100L && guid <= 111L, "动态 objguid 撞上静态建筑段：" + guid);
        }
    }

    @Test
    @DisplayName("effectId：与 objguid 独立的战斗内 INT32 序号")
    void uniqueEffectIdShouldBeIndependentIntSequence() {
        BattleRuntimeContext ctx = new BattleRuntimeContext(9601L, MINI_BATTLE_OBJ_NUM);

        assertEquals(1, ctx.nextUniqueEffectId());
        assertEquals(2, ctx.nextUniqueEffectId());
        assertEquals(3, ctx.nextUniqueEffectId());

        // 与 objguid 计数互不影响
        assertEquals(MINI_BATTLE_OBJ_NUM + 1, ctx.nextSummonObjGuid());
        assertEquals(4, ctx.nextUniqueEffectId());
    }
}
