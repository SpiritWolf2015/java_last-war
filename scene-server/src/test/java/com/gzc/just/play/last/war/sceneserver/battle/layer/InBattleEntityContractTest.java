package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Collection;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitVitalsView;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 实体身份契约与只读视图的语义锁（R1S1 / R1S2 / R2S1 / R2S2 / R3S1）。
 *
 * <p>锁定身份接口极小、视图按能力域收窄、Lombok 生成访问器满足视图、视图非快照拷贝。
 */
@DisplayName("实体身份契约与只读视图（R1S1 / R1S2 / R2S1 / R2S2 / R3S1）")
class InBattleEntityContractTest {

    @Test
    @DisplayName("R1S1 身份接口 SHALL 只声明 getId 且由 Lombok 访问器满足")
    void lombokIdAccessor_R1S1() {
        Method[] methods = InBattleEntity.class.getDeclaredMethods();
        assertEquals(1, methods.length, "R1S1 身份接口 SHALL 只声明一个方法");
        assertEquals("getObjectId", methods[0].getName(), "R1S1 唯一方法 SHALL 与 Lombok 主键访问器同名");
        assertEquals(long.class, methods[0].getReturnType(), "R1S1 主键 SHALL 为基本类型 long");
        assertTrue(UnitVitalsView.class.isAssignableFrom(GameUnit.class),
            "R1S1 GameUnit SHALL 由 Lombok 生成的 getter 满足只读视图");
        assertFalse(InBattleEntity.class.isAssignableFrom(UnitVitalsView.class),
            "R1S1 视图 SHALL NOT 继承身份契约，避免接口层次混淆");
    }

    @Test
    @DisplayName("R1S2 值载体 SHALL NOT 实现身份契约")
    void valueTypesExcluded_R1S2() {
        assertFalse(InBattleEntity.class.isAssignableFrom(UnitVitalsView.class),
            "R1S2 只读视图 SHALL NOT 进入数据源实体集合");
        assertFalse(InBattleEntity.class.isAssignableFrom(UnitTable.class),
            "R1S2 dao 表类 SHALL NOT 被当作实体");
        assertFalse(InBattleEntity.class.isAssignableFrom(BattleDataSource.class),
            "R1S2 门面 SHALL NOT 被当作实体");
    }

    @Test
    @DisplayName("R2S1 / R2S2 视图 SHALL 按能力域收窄且无写入能力")
    void noGodView_R2S1() {
        Method[] methods = UnitVitalsView.class.getDeclaredMethods();
        assertTrue(methods.length <= 15, "R2S1 单个视图 SHALL NOT 承载实体全部字段访问器");
        for (Method method : methods) {
            assertFalse(method.getName().startsWith("set"),
                "R2S2 视图 SHALL NOT 暴露状态写入方法");
        }
    }

    @Test
    @DisplayName("R3S1 数据源查询 SHALL 返回同一实体的接口视图而非拷贝")
    void viewIsSameInstance_R3S1() {
        UnitTable table = new UnitTable();
        BattleDataSource datasource = new BattleDataSource(table, new PlayerBindingTable());
        GameUnit unit = Mockito.mock(GameUnit.class);
        Mockito.when(unit.getObjectId()).thenReturn(42L);
        assertTrue(datasource.register(unit), "R3S1 合法主键 SHALL 注册成功");

        UnitVitalsView view = datasource.find(42L);
        assertSame(unit, view, "R3S1 find SHALL 返回同一实体实例");
        assertSame(unit, datasource.find(42L), "R3S1 重复 find SHALL NOT 产生两份状态");
        Collection<UnitVitalsView> all = datasource.allOf();
        assertEquals(1, all.size(), "R3S1 allOf SHALL 覆盖已注册实体");
        assertSame(unit, all.iterator().next(), "R3S1 allOf 元素 SHALL 是同一实体实例");
    }
}
