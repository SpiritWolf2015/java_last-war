package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位表骨架行为锁（R2S1 / R2S2 / R2S3 / R3S1）。
 */
@DisplayName("单位表：撞号拒绝 / 无淘汰 / 整表清空 / 具名更新（R2S1~R3S1）")
class UnitTableTest {

    private static GameUnit unit(long id) {
        GameUnit value = Mockito.mock(GameUnit.class);
        Mockito.when(value.getObjectId()).thenReturn(id);
        return value;
    }

    @Test
    @DisplayName("R2S1 主键撞号 SHALL 拒绝且保留既有实体")
    void duplicateIdRejected_R2S1() {
        UnitTable table = new UnitTable();
        GameUnit first = unit(7L);
        assertTrue(table.register(first));
        assertFalse(table.register(unit(7L)), "R2S1 撞号 SHALL 拒绝注册");
        assertSame(first, table.find(7L), "R2S1 既有实体 SHALL NOT 被覆盖");
        assertFalse(table.register(unit(0L)), "R2S1 非法主键 SHALL 拒绝注册");
    }

    @Test
    @DisplayName("R2S2 战斗进行中 SHALL NOT 因空闲或容量淘汰实体")
    void noEvictionDuringBattle_R2S2() {
        UnitTable table = new UnitTable();
        GameUnit value = unit(9L);
        assertTrue(table.register(value));
        for (int i = 0; i < 100; i++) {
            table.allOf();
            table.find(9L);
        }
        assertSame(value, table.find(9L), "R2S2 实体 SHALL 仍可按原主键取回");
    }

    @Test
    @DisplayName("R2S3 战斗结束 SHALL 整表清空")
    void clearOnBattleEnd_R2S3() {
        UnitTable table = new UnitTable();
        table.register(unit(11L));
        table.register(unit(12L));
        assertEquals(2, table.allOf().size());
        table.clear();
        assertNull(table.find(11L), "R2S3 清空后 SHALL 不可访问");
        assertTrue(table.allOf().isEmpty(), "R2S3 清空后 SHALL 无残留实体");
    }

    @Test
    @DisplayName("R3S1 具名更新 SHALL 只影响指定主键")
    void namedUpdateScopedToId_R3S1() {
        UnitTable table = new UnitTable();
        GameUnit target = unit(21L);
        GameUnit other = unit(22L);
        table.register(target);
        table.register(other);
        table.updateVitals(21L, 50, 30);
        Mockito.verify(target).setCurrentHealth(50);
        Mockito.verify(target).setCurrentMana(30);
        Mockito.verify(other, Mockito.never()).setCurrentHealth(Mockito.anyInt());
        table.updateVitals(99L, 1, 1);
        Mockito.verify(other, Mockito.never()).setCurrentMana(Mockito.anyInt());
    }
}
