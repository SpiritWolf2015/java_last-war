package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

@DisplayName("祭坛 16397 / BornSoler 正式链路")
class AltarBornSoldierSpawnTest {

    private static final long PLAYER_GUID = 401L;

    private static final long HERO_GUID = 6001L;

    private static final int ALTAR_GUID = 102;

    private static final int ALTAR_NPC_TYPE = 21023;

    private static final int ALTAR_SOLDIER_TYPE = 22001;

    /** 进程级单例在测试中显式 new 一份，并挂到 BattleSession 上供规则查询。 */
    private static final UnitConfigManager NPC_CFG = new UnitConfigManager();

    @BeforeEach
    void setUp() {
        UnitConfig altarCfg = new UnitConfig();
        altarCfg.npcCate = 3;
        altarCfg.npcCateChild = 10;
        NPC_CFG.registerNpcConfig(ALTAR_NPC_TYPE, altarCfg);

        UnitConfig soldierCfg = new UnitConfig();
        soldierCfg.npcCate = 2;
        NPC_CFG.registerNpcConfig(ALTAR_SOLDIER_TYPE, soldierCfg);
    }

    @Test
    @DisplayName("16397 上报后应消费英雄吸附槽、登记祭坛运行态并广播 icon")
    void reportShouldConsumeAbsorbAndRegisterAltarState() {
        BattleComponent component =
            BattleSessions.createComponent(7801L, "altar-report", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        component.configLookupImpl().setUnitConfig(NPC_CFG);
        session.setMapId(1000);

        List<GSToGC.NotifyAltarBSIco> altarIcons = new ArrayList<>();
        List<GSToGC.NotifyHeroInfo> heroInfos = new ArrayList<>();
        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE) {
                altarIcons.add((GSToGC.NotifyAltarBSIco) msg);
            } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE) {
                heroInfos.add((GSToGC.NotifyHeroInfo) msg);
            }
        });

        Hero hero = new Hero(HERO_GUID, PLAYER_GUID, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            session.getCapabilityBundle());
        hero.setPosX(0);
        hero.setPosZ(0);
        HeroServices.SERVICE.setAbsorbSlot(hero, 0, ALTAR_SOLDIER_TYPE, 91001);

        // 静态建筑按 objIdx 生成 objguid（对齐 C++ AddNPC）；上报侧传的是裸 objIdx（ALTAR_GUID）
        NPC altar = new NPC(session.getCapabilityBundle().nextStaticNpcObjGuid(ALTAR_GUID), ALTAR_NPC_TYPE, "altar",
            GameObjectCamp.CAMP_1, 1000, 0, 30, 10, 4, session.getCapabilityBundle()) {
            // 匿名内部类
        };
        altar.setPosX(10);
        altar.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(PLAYER_GUID, HERO_GUID);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(altar);

        assertTrue(session.reportAltarStrawSolder(PLAYER_GUID, ALTAR_GUID, ALTAR_SOLDIER_TYPE));
        assertEquals(0, HeroServices.SERVICE.getAbsorbMonsterTypeId(hero, 0));
        assertEquals(0, HeroServices.SERVICE.getAbsorbSkillId(hero, 0));
        assertTrue(session.hasAltarBornSoldierState(ALTAR_GUID));
        assertTrue(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).hasHoldNpcState(altar));
        assertEquals(ALTAR_SOLDIER_TYPE, altar.getHoldNpcObjectType());

        assertFalse(altarIcons.isEmpty(), "16397 成功后应广播祭坛 icon Add");
        GSToGC.NotifyAltarBSIco iconMsg = altarIcons.get(altarIcons.size() - 1);
        assertEquals(ALTAR_GUID, iconMsg.getAltarid());
        assertEquals(ALTAR_SOLDIER_TYPE, iconMsg.getObjtype());
        assertEquals(BattleSession.ALTAR_ICON_OP_ADD, iconMsg.getOptype());

        assertFalse(heroInfos.isEmpty(), "消费吸附槽后应同步最新 HeroInfo");
        GSToGC.NotifyHeroInfo heroInfo = heroInfos.get(heroInfos.size() - 1);
        assertEquals(HERO_GUID, heroInfo.getGuid());
        assertEquals(0, heroInfo.getAbsorb1());
        assertEquals(0, heroInfo.getAbsorb2());
    }

    @Test
    @DisplayName("祭坛到时应正式出兵、广播 BornSoler，并在死亡时回写存活数")
    void processShouldSpawnBornSolerAndDecreaseAliveCountOnDeath() {
        BattleComponent component =
            BattleSessions.createComponent(7802L, "altar-born", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        component.configLookupImpl().setUnitConfig(NPC_CFG);
        session.setMapId(1000);

        List<GSToGC.BornSoler> bornMsgs = new ArrayList<>();
        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBornSolder_VALUE) {
                bornMsgs.add((GSToGC.BornSoler) msg);
            }
        });

        Hero hero = new Hero(HERO_GUID, PLAYER_GUID, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            session.getCapabilityBundle());
        hero.setPosX(0);
        hero.setPosZ(0);
        HeroServices.SERVICE.setAbsorbSlot(hero, 0, ALTAR_SOLDIER_TYPE, 91001);

        // 静态建筑按 objIdx 生成 objguid（对齐 C++ AddNPC）；上报侧传的是裸 objIdx（ALTAR_GUID）
        NPC altar = new NPC(session.getCapabilityBundle().nextStaticNpcObjGuid(ALTAR_GUID), ALTAR_NPC_TYPE, "altar",
            GameObjectCamp.CAMP_1, 1000, 0, 30, 10, 4, session.getCapabilityBundle()) {
            // 匿名内部类
        };
        altar.setPosX(10);
        altar.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(PLAYER_GUID, HERO_GUID);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(altar);
        assertTrue(session.reportAltarStrawSolder(PLAYER_GUID, ALTAR_GUID, ALTAR_SOLDIER_TYPE));

        long dueTime = session.getAltarBornNextBornTimeMillis(ALTAR_GUID);
        ReflectionTestUtils.invokeMethod(session, "processAltarBornSoldier", dueTime - 1);
        assertEquals(2, session.getCapabilityBundle().getAllUnits().size(), "未到首延迟前不应出兵");

        ReflectionTestUtils.invokeMethod(session, "processAltarBornSoldier", dueTime);
        assertEquals(1, session.getAltarBornAliveCount(ALTAR_GUID));
        assertFalse(bornMsgs.isEmpty(), "祭坛出兵后应广播 BornSoler");

        NPC bornNpc = null;
        for (GameUnit unit : session.getCapabilityBundle().getAllUnits()) {
            if (unit instanceof NPC npc && npc.getBelongAltar() == ALTAR_GUID) {
                bornNpc = npc;
                break;
            }
        }
        assertNotNull(bornNpc, "到时应生成归属到祭坛的士兵 NPC");
        assertFalse(new NpcService(new BattlePojoQueryDao(),
            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                BattleValueFactoryServices.DAO).getOccupyPath(bornNpc).isEmpty(), "祭坛兵出生后应挂上占位路径");

        GSToGC.BornSoler bornMsg = bornMsgs.get(bornMsgs.size() - 1);
        assertEquals(ALTAR_SOLDIER_TYPE, bornMsg.getType());
        assertEquals(GameObjectCamp.CAMP_1.getCode(), bornMsg.getCamp());
        assertEquals(bornNpc.getObjectId(), bornMsg.getGuid());
        assertEquals(8334, bornMsg.getPos().getX());
        assertEquals(9182, bornMsg.getPos().getZ());

        QuerySupport.unitQuery().getCombatAccess(bornNpc).die(bornNpc);
        assertEquals(0, session.getAltarBornAliveCount(ALTAR_GUID));

        long nextBornTime = session.getAltarBornNextBornTimeMillis(ALTAR_GUID);
        assertTrue(nextBornTime > dueTime);
    }
}
