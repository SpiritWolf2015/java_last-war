package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.config.UnitCfgConsts;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;

/** 测试辅助：为 NPC mock 打桩出祭坛/基地配置链，供 NpcService 静态判定读取。 */
public final class NpcTypeConfigStub {

    private NpcTypeConfigStub() {
    }

    /** 让 new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
        new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isAltarBuildingForIcon(npc) 返回 true。 */
    public static void stubAltarBuilding(NPC npc) {
        stubConfig(npc, UnitCfgConsts.NPC_CATE_CHILD_ALTAR);
        when(npc.getObjectType()).thenReturn(GameObjectType.BUILDING);
    }

    /** 让 new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
        new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isBaseBuilding(npc) 返回 true。 */
    public static void stubBaseBuilding(NPC npc) {
        stubConfig(npc, UnitCfgConsts.NPC_CATE_CHILD_BASE);
    }

    /** 打桩 battleSession -&gt; UnitConfigManager -&gt; 指定子类型的 UnitConfig。 */
    private static void stubConfig(NPC npc, int npcCateChild) {
        UnitConfig cfg = new UnitConfig();
        cfg.npcCate = UnitCfgConsts.NPC_CATE_BUILDING;
        cfg.npcCateChild = npcCateChild;
        UnitConfigManager mgr = mock(UnitConfigManager.class);
        when(mgr.getNpcConfigByTypeId(anyInt())).thenReturn(cfg);
        BattleCapabilityBundle ctx = mock(BattleCapabilityBundle.class);
        when(ctx.getUnitConfig()).thenReturn(mgr);
        when(npc.getBattleSession()).thenReturn(ctx);
    }
}
