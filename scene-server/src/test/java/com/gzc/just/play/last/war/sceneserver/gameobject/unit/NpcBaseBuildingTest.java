package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.config.UnitCfgConsts;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * 基地判定（对齐 C++ {@code IfNPC_Building() && eNPCCateChild == eNPCChild_BUILD_Base(11)}）。
 *
 * <p>重点防的是误判：21002 商店的 npcCate 也是 3（child=12），只判 npcCate 会把商店当成基地。
 */
class NpcBaseBuildingTest {

    private static final long BATTLE_ID = 3311L;

    @Test
    @DisplayName("child=11（eNPCChild_BUILD_Base）的建筑应为基地")
    void baseChild_shouldBeBaseBuilding() {
        NPC base = registerNpc(21006, 3, UnitCfgConsts.NPC_CATE_CHILD_BASE);
        assertTrue(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isBaseBuilding(base));
        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isAltarBuildingForIcon(base));
    }

    @Test
    @DisplayName("child=10（祭坛）不应判成基地")
    void altarChild_shouldNotBeBaseBuilding() {
        NPC altar = registerNpc(21008, 3, UnitCfgConsts.NPC_CATE_CHILD_ALTAR);
        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isBaseBuilding(altar));
        assertTrue(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isAltarBuildingForIcon(altar));
    }

    @Test
    @DisplayName("child=12（21002 商店）不应判成基地：只判 npcCate==3 会误伤")
    void shopChild_shouldNotBeBaseBuilding() {
        NPC shop = registerNpc(21002, 3, 12);
        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isBaseBuilding(shop));
    }

    @Test
    @DisplayName("非建筑（野怪）即使 child=11 也不是基地")
    void nonBuilding_shouldNotBeBaseBuilding() {
        BattleComponent component =
            BattleSessions.createComponent(BATTLE_ID, "npc-base-test", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        UnitConfigManager cfgMgr = new UnitConfigManager();
        NPC monster = newNpc(20001, GameObjectCamp.CAMP_3, session);
        UnitConfig cfg = new UnitConfig();
        // npcCate=1（C++ eNPCCate_WideAnimal）：即使子类型写成 11 也不是建筑
        cfg.npcCate = 1;
        cfg.npcCateChild = UnitCfgConsts.NPC_CATE_CHILD_BASE;
        cfgMgr.registerNpcConfig(20001, cfg);
        component.configLookupImpl().setUnitConfig(cfgMgr);

        // 野怪的 objectType 不是 BUILDING，注册与否都不应被判成基地

        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).isBaseBuilding(monster));
    }

    /** NPC 是抽象类（与 BattleMapNpcManager#createStaticNpc 一致，用匿名实现）。 */
    private static NPC newNpc(int npcTypeId, GameObjectCamp camp, BattleSession session) {
        return new NPC(npcTypeId, npcTypeId, "npc-" + npcTypeId, camp, 100, 0, 30, 10, 4,
            session.getCapabilityBundle()) {
        };
    }

    private static NPC registerNpc(int npcTypeId, int npcCate, int npcCateChild) {
        BattleComponent component =
            BattleSessions.createComponent(BATTLE_ID, "npc-base-test", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        UnitConfigManager cfgMgr = new UnitConfigManager();
        UnitConfig cfg = new UnitConfig();
        cfg.npcCate = npcCate;
        cfg.npcCateChild = npcCateChild;
        cfgMgr.registerNpcConfig(npcTypeId, cfg);
        component.configLookupImpl().setUnitConfig(cfgMgr);

        NPC npc = newNpc(npcTypeId, GameObjectCamp.CAMP_1, session);
        // 注册后 NPC 才会被装配配置（isBaseBuilding 依赖 UnitConfig 取配置）

        session.getCapabilityBundle().registerUnit(npc);
        return npc;
    }
}
