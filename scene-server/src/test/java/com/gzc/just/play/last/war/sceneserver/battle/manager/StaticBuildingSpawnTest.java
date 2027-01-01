package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitCfgConsts;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMapFactory;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * 静态建筑创建（对齐 C++ LoadMapConfigNpc）与基地集合登记（C++ m_BuildingBaseSet）。
 */
@ExtendWith(MockitoExtension.class)
class StaticBuildingSpawnTest {

    private static final long BATTLE_ID = 9101L;

    private static final int MAP_ID = 1001;

    /** C++ NPCCfg.xml：21006/21007 = Base_A/Base_B（child=11）；21008/21009 = 祭坛（child=10） */
    private static final int BASE_NPC_TYPE = 21006;

    private static final int ALTAR_NPC_TYPE = 21008;

    @Test
    @DisplayName("loadMapConfigNpc：应创建静态建筑，且只有基地被登记进基地集合")
    void loadMapConfigNpc_shouldCreateBuildingsAndRegisterBasesOnly() {
        BattleComponent component =
            BattleSessions.createComponent(BATTLE_ID, "static-building", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        session.setMapId(MAP_ID);
        component.configLookupImpl().setUnitConfig(npcConfigWithBuildingCates());
        component.configLookupImpl().setMapObjConfig(new MapObjConfigManager());

        BattleMapNpcManager manager = new BattleMapNpcManager(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
            session.getCapabilityBundle(), mock(BattleWorldLifecycleService.class),
                                mock(BattleSpawnSystem.class), null,
                                    new GameUnitWriteDao(new SkillStateAccessImpl()),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                                    new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                            new GameObjectCampService(),
                        new GridNavMapFactory(), BattleValueFactoryServices.DAO);

        int created = manager.loadMapConfigNpc();

        // map1001 的 SS_MapObjConfig.xml 共 14 条静态物件
        assertEquals(14, created);
        // 基地为 objIdx 1（21006）与 objIdx 6（21007），阵营 1 / 2
        assertEquals(2, manager.getBaseBuildings().size());
        long baseGuid1 = session.getCapabilityBundle().nextStaticNpcObjGuid(1);
        long baseGuid6 = session.getCapabilityBundle().nextStaticNpcObjGuid(6);
        assertTrue(manager.getBaseBuildings().containsKey(baseGuid1));
        assertTrue(manager.getBaseBuildings().containsKey(baseGuid6));
        // 祭坛（objIdx 2/3，child=10）不应被登记为基地
        assertFalse(manager.getBaseBuildings().containsKey(session.getCapabilityBundle().nextStaticNpcObjGuid(2)));
        assertFalse(manager.getBaseBuildings().containsKey(session.getCapabilityBundle().nextStaticNpcObjGuid(3)));
    }

    @Test
    @DisplayName("findLoserBaseObjGuid：按阵营奇偶取败方基地（对齐 C++ PostMsgToGC_BattleResult）")
    void findLoserBaseObjGuid_shouldPickOppositeCampBase() {
        BattleComponent component =
            BattleSessions.createComponent(BATTLE_ID, "static-building-loser", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        session.setMapId(MAP_ID);
        component.configLookupImpl().setUnitConfig(npcConfigWithBuildingCates());
        component.configLookupImpl().setMapObjConfig(new MapObjConfigManager());

        BattleMapNpcManager manager = new BattleMapNpcManager(session.getCapabilityBundle(),
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
            session.getCapabilityBundle(), mock(BattleWorldLifecycleService.class),
                                mock(BattleSpawnSystem.class), null,
                                    new GameUnitWriteDao(new SkillStateAccessImpl()),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
                                    new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                            new GameObjectCampService(),
                        new GridNavMapFactory(), BattleValueFactoryServices.DAO);
        manager.loadMapConfigNpc();

        // 阵营 2 获胜时，败方基地是阵营 1 的基地（objIdx 1）
        assertEquals(session.getCapabilityBundle().nextStaticNpcObjGuid(1), manager.findLoserBaseObjGuid(2));
        // 阵营 1 获胜时，败方基地是阵营 2 的基地（objIdx 6）
        assertEquals(session.getCapabilityBundle().nextStaticNpcObjGuid(6), manager.findLoserBaseObjGuid(1));
        // 无胜者（全员离线结束）没有败方基地
        assertEquals(0L, manager.findLoserBaseObjGuid(0));
    }

    private static UnitConfigManager npcConfigWithBuildingCates() {
        UnitConfigManager cfg = new UnitConfigManager();
        UnitConfig base = new UnitConfig();
        base.npcCate = UnitCfgConsts.NPC_CATE_BUILDING;
        base.npcCateChild = UnitCfgConsts.NPC_CATE_CHILD_BASE;
        cfg.registerNpcConfig(BASE_NPC_TYPE, base);
        cfg.registerNpcConfig(21007, base);

        UnitConfig altar = new UnitConfig();
        altar.npcCate = UnitCfgConsts.NPC_CATE_BUILDING;
        altar.npcCateChild = UnitCfgConsts.NPC_CATE_CHILD_ALTAR;
        cfg.registerNpcConfig(ALTAR_NPC_TYPE, altar);
        cfg.registerNpcConfig(21009, altar);
        return cfg;
    }
}
