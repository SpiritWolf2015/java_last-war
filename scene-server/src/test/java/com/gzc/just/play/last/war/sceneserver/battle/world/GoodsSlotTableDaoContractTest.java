package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

/**
 * scenario「改用具名更新入口后恢复绿灯」：道具槽状态变更 SHALL 经以主键定位的具名更新入口。
 *
 * <p>对应 spec delta 的 MODIFIED requirement「业务侧 SHALL NOT 直接调用实体的状态写入方法（J7）」。</p>
 */
@DisplayName("GoodsSlotTable 具名更新入口（改用具名更新入口后恢复绿灯）")
class GoodsSlotTableDaoContractTest {

    @Test
    @DisplayName("should_write_goods_slot_via_named_dao_update：按主键写入与清空道具槽")
    void should_write_goods_slot_via_named_dao_update() {
        UnitTable unitTable = new UnitTable();
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        unitTable.register(hero);
        GoodsSlotTable table = new GoodsSlotTable(unitTable,
            new GameUnitWriteDao(new SkillStateAccessImpl()));

        assertTrue(table.contains(1001L), "本场战斗数据源 SHALL 按主键持有该英雄");
        assertFalse(table.contains(2002L), "未登记主键 SHALL NOT 被解析");

        table.setGoodsSlot(1001L, 0, 5566, 9566, 1, false,
            HeroConsts.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL,
            new HeroGoodsSlotService(new ProcessHeroQueryDao(), HeroServices.SERVICE));
        assertEquals(5566, table.getGoodsTypeIdAt(1001L, 0, HeroServices.SERVICE));
        assertEquals(9566, table.getGoodsSkillIdAt(1001L, 0, HeroServices.SERVICE));
        assertEquals(1, table.getGoodsCountAt(1001L, 0, HeroServices.SERVICE));
        assertTrue(table.hasGoodsAt(1001L, 0, HeroServices.SERVICE));

        table.clearGoodsSlot(1001L, 0, QuerySupport.unitQuery().getBehaviorAccess(hero));
        assertFalse(table.hasGoodsAt(1001L, 0, HeroServices.SERVICE), "具名清槽入口 SHALL 只影响该主键的该槽位");
    }
}
