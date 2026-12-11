package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 数据源门面骨架行为锁（R1S1 / R1S2 / R3S1）。
 */
@DisplayName("数据源门面：只读视图 / 更新即时生效（R1S1 / R1S2 / R3S1）")
class BattleDataSourceTest {

    private static GameUnit unit(long id) {
        GameUnit value = Mockito.mock(GameUnit.class);
        Mockito.when(value.getObjectId()).thenReturn(id);
        return value;
    }

    @Test
    @DisplayName("R1S1 全量遍历 SHALL 只给只读视图，SHALL NOT 交出可写容器")
    void allOfReturnsReadOnlyView_R1S1() {
        UnitTable table = new UnitTable();
        BattleDataSource datasource = new BattleDataSource(table, new PlayerBindingTable());
        datasource.register(unit(31L));
        Collection<UnitVitalsView> views = datasource.allOf();
        assertThrows(UnsupportedOperationException.class,
            () -> views.clear(), "R1S1 视图集合 SHALL NOT 可增删改");
    }

    @Test
    @DisplayName("R1S2 具名更新后读取 SHALL 立即生效且无需写回")
    void updateVisibleWithoutSave_R1S2() {
        BattleDataSource datasource = new BattleDataSource(new UnitTable(), new PlayerBindingTable());
        GameUnit value = unit(32L);
        assertTrue(datasource.register(value));
        datasource.updateVitals(32L, 70, 40);
        Mockito.verify(value).setCurrentHealth(70);
        Mockito.verify(value).setCurrentMana(40);
        assertSame(value, datasource.find(32L), "R1S2 无需 save SHALL 仍是同一实体");
    }

    @Test
    @DisplayName("R3S1 注销后 SHALL 不再可查询")
    void unregisterRemovesView_R3S1() {
        BattleDataSource datasource = new BattleDataSource(new UnitTable(), new PlayerBindingTable());
        datasource.register(unit(33L));
        datasource.unregister(33L);
        assertNull(datasource.find(33L), "R3S1 注销后 SHALL 不可访问");
        assertTrue(datasource.allOf().isEmpty());
    }
}
