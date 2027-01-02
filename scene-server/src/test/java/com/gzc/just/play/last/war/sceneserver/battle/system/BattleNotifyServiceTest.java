package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.ReleaseWay;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotAccess;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

@DisplayName("BattleNotifyService：协议通知收口")
class BattleNotifyServiceTest {

    /** 英雄道具槽写入规则的实例承载者。 */
    private static final HeroGoodsSlotAccess HERO_GOODS_SLOT_ACCESS =
        new HeroGoodsSlotService(new ProcessHeroQueryDao(), HeroServices.SERVICE);

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId, GameObjectCamp camp) {
            super(objectId, npcTypeId, "test-npc", camp, 1000, 0, 10, 10, 10);
        }

        public TestNpc(long objectId, int npcTypeId, GameObjectCamp camp, BattleSession session) {
            super(objectId, npcTypeId, "test-npc", camp, 1000, 0, 10, 10, 10,
                session.getCapabilityBundle());
        }
    }

    @Test
    @DisplayName("notifyHeroRebornTimes：应向用户单播当前复活价格与剩余次数")
    void notifyHeroRebornTimesShouldUnicastCurrentCostAndRemainingCount() throws Exception {
        BattleSession session = BattleSessions.create(22L, "notify-reborn-times");
        List<GSToGC.RebornTimes> rebornMsgs = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (guid == 501L && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroRebornTimes_VALUE) {
                try {
                    rebornMsgs.add(GSToGC.RebornTimes.parseFrom(payload));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(), null,
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        Hero hero = new Hero(8801L, 501L, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).die(hero);
        hero.setGems(20);

        notifyService.notifyHeroRebornTimes(501L, hero, 0, true);

        assertEquals(1, rebornMsgs.size());
        GSToGC.RebornTimes msg = rebornMsgs.get(0);
        assertEquals(8801L, msg.getMasterguid());
        assertEquals(HeroConsts.FIRST_BUY_REBORN_COST, msg.getGold());
        assertEquals(HeroConsts.BASE_REBORN_TIMES, msg.getRebornTime());
        assertEquals(0, msg.getRemainTimes());
        assertTrue(msg.getSendtimes() > 0);
    }

    @Test
    @DisplayName("notifyFuryValueChanged/notifyFuryStateChanged：应区分 self+OB 私有路由与可见 watcher 广播")
    void notifyFuryProtocolsShouldSeparateSelfObAndVisibleWatcherRoutes() throws Exception {
        BattleSession session = BattleSessions.create(20L, "notify-fury");

        long ownerPlayerGuid = 301L;
        long ownerHeroGuid = 5001L;
        long visiblePlayerGuid = 302L;
        long visibleHeroGuid = 5002L;
        long observerPlayerGuid = 303L;

        Map<Long, List<GSToGC.FuryVal>> furyVals = new HashMap<>();
        Map<Long, List<GSToGC.FuryState>> furyStates = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE) {
                    GSToGC.FuryVal msg = GSToGC.FuryVal.parseFrom(payload);
                    furyVals.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE) {
                    GSToGC.FuryState msg = GSToGC.FuryState.parseFrom(payload);
                    furyStates.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero ownerHero =
            new Hero(ownerHeroGuid, ownerPlayerGuid, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 100,
                session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(ownerHero).initialize(ownerHero);
        ownerHero.setVisible(true);
        ownerHero.setActive(true);
        ownerHero.setPosX(0);
        ownerHero.setPosZ(0);
        HeroServices.SERVICE.setCurrentFuryValue(ownerHero, 100);
        QuerySupport.unitQuery().getBehaviorAccess(ownerHero).tryEnterFuryRunState(ownerHero, 1000L);

        Hero visibleHero = new Hero(visibleHeroGuid, visiblePlayerGuid, 13002, "HeroB", "P2", GameObjectCamp.CAMP_1,
            1000, 100, session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(visibleHero).initialize(visibleHero);
        visibleHero.setVisible(true);
        visibleHero.setActive(true);
        visibleHero.setPosX(20);
        visibleHero.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(visiblePlayerGuid, visibleHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(observerPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(observerPlayerGuid, true);
        session.getCapabilityBundle().registerUnit(ownerHero);
        session.getCapabilityBundle().registerUnit(visibleHero);
        session.getCapabilityBundle().getSightSystem().tick(1000L,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        furyVals.clear();
        furyStates.clear();

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        notifyService.notifyFuryStateChanged(ownerHeroGuid);
        notifyService.notifyFuryValueChanged(ownerHeroGuid);

        List<GSToGC.FuryState> ownerStateMsgs = furyStates.get(ownerPlayerGuid);
        assertNotNull(ownerStateMsgs, "英雄本人应收到 FuryState 广播");
        assertEquals(HeroConsts.FURY_STATE_RUN, ownerStateMsgs.get(ownerStateMsgs.size() - 1).getState());
        List<GSToGC.FuryState> visibleStateMsgs = furyStates.get(visiblePlayerGuid);
        assertNotNull(visibleStateMsgs, "普通可见 watcher 应收到 FuryState 广播");
        List<GSToGC.FuryState> observerStateMsgs = furyStates.get(observerPlayerGuid);
        assertNotNull(observerStateMsgs, "OB watcher 应收到 FuryState 广播");

        List<GSToGC.FuryVal> ownerValueMsgs = furyVals.get(ownerPlayerGuid);
        assertNotNull(ownerValueMsgs, "英雄本人应收到 FuryValue 私有同步");
        GSToGC.FuryVal ownerValueMsg = ownerValueMsgs.get(ownerValueMsgs.size() - 1);
        assertEquals(ownerHeroGuid, ownerValueMsg.getGuid());
        assertEquals(0, ownerValueMsg.getFury());
        assertFalse(furyVals.containsKey(visiblePlayerGuid), "普通可见 watcher 不应收到 FuryValue 私有同步");
        List<GSToGC.FuryVal> observerValueMsgs = furyVals.get(observerPlayerGuid);
        assertNotNull(observerValueMsgs, "OB watcher 应收到 FuryValue 私有同步");
        assertEquals(ownerHeroGuid, observerValueMsgs.get(observerValueMsgs.size() - 1).getGuid());
    }

    @Test
    @DisplayName("castSkill/notifySkillInfoChanged：应仅向英雄本人和 OB watcher 实时同步 SkillInfo")
    void castSkillShouldSyncSkillInfoToSelfAndObserversOnly() throws Exception {
        BattleSession session = BattleSessions.create(26L, "notify-skill-self-ob");

        long ownerPlayerGuid = 321L;
        long ownerHeroGuid = 5201L;
        long visiblePlayerGuid = 322L;
        long observerPlayerGuid = 323L;
        int heroTypeId = 13004;

        Map<Long, List<GSToGC.NotifySkillInfo>> skillInfos = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo_VALUE) {
                    skillInfos.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.NotifySkillInfo.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        UnitConfig heroCfg = new UnitConfig();
        heroCfg.heroSkillList = new int[]{92001, 92002, 92011, 92012, 92003, 0, 0};
        session.getCapabilityBundle().getUnitConfig().registerHeroConfig(heroTypeId, heroCfg);
        registerSkillConfig(session, 92001, 5000);
        registerSkillConfig(session, 92002, 5000);
        registerSkillConfig(session, 92011, 5000);
        registerSkillConfig(session, 92012, 5000);
        registerSkillConfig(session, 92003, 5000);

        Hero hero = new Hero(ownerHeroGuid, ownerPlayerGuid, heroTypeId, "HeroSkill", "P5", GameObjectCamp.CAMP_1, 1000,
            100, session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setCurrentMana(100);
        HeroServices.SERVICE.setCurrentFuryValue(hero, HeroServices.SERVICE.getMaxFuryValue(hero));
        assertTrue(QuerySupport.unitQuery().getBehaviorAccess(hero).tryEnterFuryRunState(hero, 1000L));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(visiblePlayerGuid, 6202L);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(observerPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(observerPlayerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        UnitSkillManagerAccess skillManager = session.getCapabilityBundle().getSkillManager(ownerHeroGuid);
        assertNotNull(skillManager);
        assertNotNull(skillManager.ensureSkill(92001));
        assertTrue(skillManager.castSkill(92001));

        List<GSToGC.NotifySkillInfo> ownerMsgs = skillInfos.get(ownerPlayerGuid);
        assertNotNull(ownerMsgs, "英雄本人应收到实时 SkillInfo");
        assertEquals(5, ownerMsgs.size());
        Map<Integer, GSToGC.NotifySkillInfo> ownerBySlot = new HashMap<>();
        for (GSToGC.NotifySkillInfo msg : ownerMsgs) {
            ownerBySlot.put(msg.getSkillslot(), msg);
        }
        assertEquals(92011, ownerBySlot.get(0).getSkillid(), "爆气运行态下 1 号槽实时通知应映射为 GasSkill1");
        assertTrue(ownerBySlot.get(0).getTime() > 0, "实时 SkillInfo 应体现剩余冷却");
        assertEquals(92012, ownerBySlot.get(1).getSkillid(), "爆气运行态下 2 号槽实时通知应映射为 GasSkill2");

        assertFalse(skillInfos.containsKey(visiblePlayerGuid), "普通 watcher 不应收到实时 SkillInfo 私有同步");
        List<GSToGC.NotifySkillInfo> observerMsgs = skillInfos.get(observerPlayerGuid);
        assertNotNull(observerMsgs, "OB watcher 应收到实时 SkillInfo");
        assertEquals(5, observerMsgs.size());
    }

    @Test
    @DisplayName("notifyCurCp/notifyGoodsInfoChanged：应仅发给英雄本人和 OB watcher")
    void notifyPrivateHeroRuntimeShouldSendToSelfAndObserversOnly() throws Exception {

        BattleSession session = BattleSessions.create(25L, "notify-private-self-ob");

        long ownerPlayerGuid = 311L;
        long ownerHeroGuid = 5101L;
        long visiblePlayerGuid = 312L;
        long observerPlayerGuid = 313L;

        Map<Long, List<GSToGC.CurCP>> cpMsgs = new HashMap<>();
        Map<Long, List<GSToGC.NotifyGoodsInfo>> goodsMsgs = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP_VALUE) {
                    cpMsgs.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.CurCP.parseFrom(payload));
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE) {
                    goodsMsgs.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.NotifyGoodsInfo.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero =
            new Hero(ownerHeroGuid, ownerPlayerGuid, 13003, "HeroD", "P4", GameObjectCamp.CAMP_2, 1000, 100,
                session.getCapabilityBundle());
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, 0, 93011, 93111, 2, false);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(visiblePlayerGuid, 6102L);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(observerPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(observerPlayerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        notifyService.notifyCurCp(ownerHeroGuid, 23, 45);
        notifyService.notifyGoodsInfoChanged(ownerHeroGuid);

        assertNotNull(cpMsgs.get(ownerPlayerGuid), "英雄本人应收到 CurCP");
        assertNotNull(cpMsgs.get(observerPlayerGuid), "OB watcher 应收到 CurCP");
        assertFalse(cpMsgs.containsKey(visiblePlayerGuid), "普通玩家不应收到 CurCP 私有同步");

        List<GSToGC.NotifyGoodsInfo> ownerGoodsMsgs = goodsMsgs.get(ownerPlayerGuid);
        assertNotNull(ownerGoodsMsgs, "英雄本人应收到 GoodsInfo");
        GSToGC.NotifyGoodsInfo ownerGoods = ownerGoodsMsgs.get(ownerGoodsMsgs.size() - 1);
        assertEquals(ownerHeroGuid, ownerGoods.getGuid());
        assertEquals(1, ownerGoods.getInfoCount());
        assertEquals(93011, ownerGoods.getInfo(0).getTyepid());
        assertNotNull(goodsMsgs.get(observerPlayerGuid), "OB watcher 应收到 GoodsInfo");
        assertFalse(goodsMsgs.containsKey(visiblePlayerGuid), "普通玩家不应收到 GoodsInfo 私有同步");
    }

    @Test
    @DisplayName("sendFuryValueSnapshotToWatcher/sendFuryStateSnapshotToWatcher：应向重连玩家单播自己英雄怒气快照")
    void sendFurySnapshotsToWatcherShouldUnicastHeroFuryStateAndValue() throws Exception {

        BattleSession session = BattleSessions.create(23L, "notify-fury-reconnect");

        long playerGuid = 302L;
        long heroGuid = 5002L;
        List<GSToGC.FuryVal> furyVals = new ArrayList<>();
        List<GSToGC.FuryState> furyStates = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (guid == playerGuid && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE) {
                    furyVals.add(GSToGC.FuryVal.parseFrom(payload));
                } else if (guid == playerGuid && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE) {
                    furyStates.add(GSToGC.FuryState.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero = new Hero(heroGuid, playerGuid, 13001, "HeroB", "P2", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        HeroServices.SERVICE.setCurrentFuryValue(hero, 77);
        HeroServices.SERVICE.setFuryState(hero, HeroConsts.FURY_STATE_FULL);

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        notifyService.sendFuryValueSnapshotToWatcher(playerGuid, hero);
        notifyService.sendFuryStateSnapshotToWatcher(playerGuid, hero);

        assertEquals(1, furyVals.size());
        assertEquals(heroGuid, furyVals.get(0).getGuid());
        assertEquals(HeroServices.SERVICE.furyValueOf(hero), furyVals.get(0).getFury());

        assertEquals(1, furyStates.size());
        assertEquals(heroGuid, furyStates.get(0).getGuid());
        assertEquals(HeroConsts.FURY_STATE_FULL, furyStates.get(0).getState());
    }

    @Test
    @DisplayName("sendSkillInfoSnapshotToWatcher/sendGoodsInfoSnapshotToWatcher/sendAbsorbInfoSnapshotToWatcher：应向重连玩家单播私有快照")
    void sendReconnectPrivateSnapshotsShouldUnicastSkillGoodsAndAbsorbInfo() throws Exception {
        BattleSession session = BattleSessions.create(24L, "notify-reconnect-private");

        long playerGuid = 303L;
        long heroGuid = 5003L;
        int heroTypeId = 13002;

        List<GSToGC.NotifySkillInfo> skillInfos = new ArrayList<>();
        List<GSToGC.NotifyGoodsInfo> goodsInfos = new ArrayList<>();
        List<GSToGC.AbsorbRes> absorbInfos = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (guid == playerGuid && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo_VALUE) {
                    skillInfos.add(GSToGC.NotifySkillInfo.parseFrom(payload));
                } else if (guid == playerGuid && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE) {
                    goodsInfos.add(GSToGC.NotifyGoodsInfo.parseFrom(payload));
                } else if (guid == playerGuid
                    && otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyAbsorbMonsterResult_VALUE) {
                    absorbInfos.add(GSToGC.AbsorbRes.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        UnitConfig heroCfg = new UnitConfig();
        heroCfg.heroSkillList = new int[]{91001, 91002, 91011, 91012, 91003, 0, 0};
        session.getCapabilityBundle().getUnitConfig().registerHeroConfig(heroTypeId, heroCfg);
        registerSkillConfig(session, 91001, 5000);
        registerSkillConfig(session, 91002, 5000);
        registerSkillConfig(session, 91011, 5000);
        registerSkillConfig(session, 91012, 5000);
        registerSkillConfig(session, 91003, 5000);
        registerSkillConfig(session, 93101, 3000);
        registerSkillConfig(session, 93102, 3000);

        Hero hero =
            new Hero(heroGuid, playerGuid, heroTypeId, "HeroC", "P3", GameObjectCamp.CAMP_1, 1000, 100,
                session.getCapabilityBundle());
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, 0, 93001, 93101, 2, true);
        HeroServices.SERVICE.setGoodsComposedAt(hero, 0, true);
        HeroServices.SERVICE.setGoodsStateAt(hero, 0, 2, 1234L);
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, 2, 93002, 93102, 1, false,
            HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE);

        HeroServices.SERVICE.setAbsorbSlot(hero, 0, 30001, 94001);
        HeroServices.SERVICE.setAbsorbSlot(hero, 1, 30002, 94002);
        HeroServices.SERVICE.setCurrentFuryValue(hero, HeroServices.SERVICE.getMaxFuryValue(hero));
        assertTrue(QuerySupport.unitQuery().getBehaviorAccess(hero).tryEnterFuryRunState(hero, 1000L));
        session.getCapabilityBundle().registerUnit(hero);

        Skill skillSlot1 = session.getCapabilityBundle().getSkillManager(heroGuid).ensureSkill(91001);
        Skill goodsSkill2 = session.getCapabilityBundle().getSkillManager(heroGuid).ensureSkill(93102);

        assertNotNull(skillSlot1);
        assertNotNull(goodsSkill2);
        long now = System.currentTimeMillis();
        skillSlot1.cast(now);
        goodsSkill2.cast(now);

        // 只统计重连私有快照阶段新增的消息，避免把实时冷却通知混进来。
        skillInfos.clear();
        goodsInfos.clear();
        absorbInfos.clear();

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));

        notifyService.sendSkillInfoSnapshotToWatcher(playerGuid, hero);
        notifyService.sendGoodsInfoSnapshotToWatcher(playerGuid, hero);
        notifyService.sendAbsorbInfoSnapshotToWatcher(playerGuid, hero);

        assertEquals(5, skillInfos.size());
        Map<Integer, GSToGC.NotifySkillInfo> skillBySlot = new HashMap<>();
        for (GSToGC.NotifySkillInfo info : skillInfos) {
            skillBySlot.put(info.getSkillslot(), info);
        }
        assertEquals(91011, skillBySlot.get(0).getSkillid(), "爆气运行态下 1 号技能槽应映射为 GasSkill1");
        assertTrue(skillBySlot.get(0).getTime() > 0, "爆气映射后仍应沿用原普通槽位的冷却快照");
        assertEquals(91012, skillBySlot.get(1).getSkillid(), "爆气运行态下 2 号技能槽应映射为 GasSkill2");
        assertEquals(91011, skillBySlot.get(2).getSkillid());
        assertEquals(91012, skillBySlot.get(3).getSkillid());
        assertEquals(91003, skillBySlot.get(4).getSkillid());

        assertEquals(1, goodsInfos.size());
        GSToGC.NotifyGoodsInfo goodsMsg = goodsInfos.get(0);
        assertEquals(heroGuid, goodsMsg.getGuid());
        assertEquals(2, goodsMsg.getInfoCount());
        Map<Integer, GSToGC.NotifyGoodsInfo.GoodsInfo> goodsByPos = new HashMap<>();
        for (GSToGC.NotifyGoodsInfo.GoodsInfo info : goodsMsg.getInfoList()) {
            goodsByPos.put(info.getPos(), info);
        }
        assertEquals(93001, goodsByPos.get(0).getTyepid());
        assertEquals(2, goodsByPos.get(0).getNum());
        assertTrue(goodsByPos.get(0).getIfComposed(), "新合成出的物品应透传 ifComposed 展示位");
        assertEquals(2, goodsByPos.get(0).getState());
        assertEquals(93002, goodsByPos.get(2).getTyepid());
        assertEquals(HeroConsts.GOODS_SPECIFICA_FLAG_INFINITE_USE, goodsByPos.get(2).getNum(),
            "无限使用物品应沿用 C++ 的 -1 数量展示口径");
        assertTrue(goodsByPos.get(2).getStatetime() > 0, "已进入冷却的物品技能应回填剩余时间");

        assertEquals(1, absorbInfos.size());
        GSToGC.AbsorbRes absorbMsg = absorbInfos.get(0);
        assertEquals(heroGuid, absorbMsg.getGuid());
        assertTrue(absorbMsg.getRes());
        assertEquals(30001, absorbMsg.getAbsorb1());
        assertEquals(30002, absorbMsg.getAbsorb2());
    }

    @Test
    @DisplayName("updateAltarHeldNpcIcon：应更新运行态并向可见 watcher 广播 add/del")
    void updateAltarHeldNpcIconShouldBroadcastAddAndDel() throws Exception {

        BattleSession session = BattleSessions.create(21L, "notify-altar-icon");

        UnitConfig altarCfg = new UnitConfig();
        altarCfg.npcCate = 3;
        altarCfg.npcCateChild = 10;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(21023, altarCfg);

        long playerGuid = 401L;
        long heroGuid = 6001L;
        long altarGuid = 7001L;
        int holdNpcType = 22001;

        Map<Long, List<GSToGC.NotifyAltarBSIco>> altarIcons = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE) {
                try {
                    GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.parseFrom(payload);
                    altarIcons.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        Hero hero = new Hero(heroGuid, playerGuid, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        TestNpc altar = new TestNpc(altarGuid, 21023, GameObjectCamp.CAMP_2, session);
        QuerySupport.unitQuery().getCombatAccess(altar).initialize(altar);
        altar.setVisible(true);
        altar.setActive(true);
        altar.setPosX(15);
        altar.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(altar);

        long nowMillis = 1000L;
        session.getCapabilityBundle().getSightSystem().tick(nowMillis,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        altarIcons.clear();
        session.getCapabilityBundle().updateAltarHeldNpcIcon(altarGuid, holdNpcType, heroGuid, true);

        assertTrue(new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                    BattleValueFactoryServices.DAO).hasHoldNpcState(altar),
            "启用后应写入祭坛持有图标状态");
        assertEquals(holdNpcType, altar.getHoldNpcObjectType());
        List<GSToGC.NotifyAltarBSIco> addMsgs = altarIcons.get(playerGuid);
        assertNotNull(addMsgs, "可见 watcher 应收到 icon add 广播");
        GSToGC.NotifyAltarBSIco addMsg = addMsgs.get(addMsgs.size() - 1);
        assertEquals((int) altarGuid, addMsg.getAltarid());
        assertEquals(holdNpcType, addMsg.getObjtype());
        assertEquals(BattleSession.ALTAR_ICON_OP_ADD, addMsg.getOptype());

        altarIcons.clear();
        session.getCapabilityBundle().updateAltarHeldNpcIcon(altarGuid, 0, 0, false);

        assertFalse(new NpcService(new BattlePojoQueryDao(),
                new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                    BattleValueFactoryServices.DAO).hasHoldNpcState(altar),
            "关闭后应清空祭坛持有图标状态");
        List<GSToGC.NotifyAltarBSIco> delMsgs = altarIcons.get(playerGuid);
        assertNotNull(delMsgs, "可见 watcher 应收到 icon del 广播");
        GSToGC.NotifyAltarBSIco delMsg = delMsgs.get(delMsgs.size() - 1);
        assertEquals((int) altarGuid, delMsg.getAltarid());
        assertEquals(holdNpcType, delMsg.getObjtype());
        assertEquals(BattleSession.ALTAR_ICON_OP_DEL, delMsg.getOptype());
    }

    @Test
    @DisplayName("notifyExpChanged：应仅向英雄本人和 OB watcher 发送经验消息")
    void notifyExpChangedShouldSendToSelfAndObserversOnly() throws Exception {
        BattleSession session = BattleSessions.create(27L, "notify-exp");

        long ownerPlayerGuid = 331L;
        long ownerHeroGuid = 5301L;
        long visiblePlayerGuid = 332L;
        long observerPlayerGuid = 333L;

        Map<Long, List<GSToGC.Exp>> expMsgs = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyExpInfo_VALUE) {
                    expMsgs.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.Exp.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero =
            new Hero(ownerHeroGuid, ownerPlayerGuid, 13001, "HeroExp", "P6", GameObjectCamp.CAMP_1, 1000, 100,
                session.getCapabilityBundle());
        hero.setExperience(500L);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(visiblePlayerGuid, 6302L);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(observerPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(observerPlayerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        notifyService.notifyExpChanged(ownerHeroGuid);

        List<GSToGC.Exp> ownerMsgs = expMsgs.get(ownerPlayerGuid);
        assertNotNull(ownerMsgs, "英雄本人应收到经验消息");
        assertEquals(ownerHeroGuid, ownerMsgs.get(ownerMsgs.size() - 1).getGuid());
        assertEquals(500, ownerMsgs.get(ownerMsgs.size() - 1).getExp());

        assertFalse(expMsgs.containsKey(visiblePlayerGuid), "普通 watcher 不应收到经验私有同步");

        List<GSToGC.Exp> observerMsgs = expMsgs.get(observerPlayerGuid);
        assertNotNull(observerMsgs, "OB watcher 应收到经验消息");
        assertEquals(ownerHeroGuid, observerMsgs.get(observerMsgs.size() - 1).getGuid());
    }

    @Test
    @DisplayName("notifyKillNPCChanged：应仅向英雄本人和 OB watcher 发送击杀NPC计数消息")
    void notifyKillNPCChangedShouldSendToSelfAndObserversOnly() throws Exception {
        BattleSession session = BattleSessions.create(28L, "notify-kill-npc");

        long ownerPlayerGuid = 341L;
        long ownerHeroGuid = 5401L;
        long visiblePlayerGuid = 342L;
        long observerPlayerGuid = 343L;

        Map<Long, List<GSToGC.NotifyKillNPC>> killNpcMsgs = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyKillNPC_VALUE) {
                    killNpcMsgs.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.NotifyKillNPC.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero = new Hero(ownerHeroGuid, ownerPlayerGuid, 13001, "HeroKillNPC", "P7", GameObjectCamp.CAMP_1, 1000,
            100, session.getCapabilityBundle());
        QuerySupport.unitQuery().getBehaviorAccess(hero).addKillNPC(hero);
        QuerySupport.unitQuery().getBehaviorAccess(hero).addKillNPC(hero);
        QuerySupport.unitQuery().getBehaviorAccess(hero).addKillNPC(hero);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(visiblePlayerGuid, 6402L);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(observerPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(observerPlayerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        notifyService.notifyKillNPCChanged(ownerHeroGuid);

        List<GSToGC.NotifyKillNPC> ownerMsgs = killNpcMsgs.get(ownerPlayerGuid);
        assertNotNull(ownerMsgs, "英雄本人应收到击杀NPC计数消息");
        assertEquals(ownerHeroGuid, ownerMsgs.get(ownerMsgs.size() - 1).getGuid());
        assertEquals(3, ownerMsgs.get(ownerMsgs.size() - 1).getKillnum());

        assertFalse(killNpcMsgs.containsKey(visiblePlayerGuid), "普通 watcher 不应收到击杀NPC计数私有同步");

        List<GSToGC.NotifyKillNPC> observerMsgs = killNpcMsgs.get(observerPlayerGuid);
        assertNotNull(observerMsgs, "OB watcher 应收到击杀NPC计数消息");
        assertEquals(ownerHeroGuid, observerMsgs.get(observerMsgs.size() - 1).getGuid());
        assertEquals(3, observerMsgs.get(observerMsgs.size() - 1).getKillnum());
    }

    @Test
    @DisplayName("notifyHeroReborn：应仅向英雄本人和 OB watcher 发送复活消息")
    void notifyHeroRebornShouldSendToSelfAndObserversOnly() throws Exception {
        BattleSession session = BattleSessions.create(29L, "notify-reborn");

        long ownerPlayerGuid = 351L;
        long ownerHeroGuid = 5501L;
        long visiblePlayerGuid = 352L;
        long observerPlayerGuid = 353L;

        Map<Long, Integer> rebornMsgCount = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn_VALUE) {
                rebornMsgCount.computeIfAbsent(guid, k -> 0);
                rebornMsgCount.put(guid, rebornMsgCount.get(guid) + 1);
            }
            return true;
        });

        Hero hero = new Hero(ownerHeroGuid, ownerPlayerGuid, 13001, "HeroReborn", "P8", GameObjectCamp.CAMP_1, 1000,
            100, session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).die(hero);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(visiblePlayerGuid, 6502L);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(observerPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(observerPlayerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        notifyService.notifyHeroReborn(ownerHeroGuid);

        assertTrue(rebornMsgCount.containsKey(ownerPlayerGuid), "英雄本人应收到复活消息");
        assertEquals(1, rebornMsgCount.get(ownerPlayerGuid).intValue());

        assertFalse(rebornMsgCount.containsKey(visiblePlayerGuid), "普通 watcher 不应收到复活消息");

        assertTrue(rebornMsgCount.containsKey(observerPlayerGuid), "OB watcher 应收到复活消息");
        assertEquals(1, rebornMsgCount.get(observerPlayerGuid).intValue());
    }

    @Test
    @DisplayName("notifyBuyRebornSuccess：应仅向英雄本人和 OB watcher 发送购买复活成功消息")
    void notifyBuyRebornSuccessShouldSendToSelfAndObserversOnly() throws Exception {
        BattleSession session = BattleSessions.create(30L, "notify-buy-reborn-success");

        long ownerPlayerGuid = 361L;
        long ownerHeroGuid = 5601L;
        long visiblePlayerGuid = 362L;
        long observerPlayerGuid = 363L;

        Map<Long, List<GSToGC.RebornSuccess>> rebornSuccessMsgs = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess_VALUE) {
                    rebornSuccessMsgs.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.RebornSuccess.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero = new Hero(ownerHeroGuid, ownerPlayerGuid, 13001, "HeroBuyReborn", "P9", GameObjectCamp.CAMP_1, 1000,
            100, session.getCapabilityBundle());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(visiblePlayerGuid, 6602L);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(observerPlayerGuid, 0L);
        session.getCapabilityBundle().setPlayerObserver(observerPlayerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        BattleNotifyService notifyService = new BattleNotifyService(session.getCapabilityBundle(),
            session.getCapabilityBundle().getSightSystem(),
                                session.getUnitRegistry(), session.getCapabilityBundle().getUnitConfig(),
                    session.getPlayerRegistry(), QuerySupport.unitQuery(), HeroServices.SERVICE,
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                                new NpcService(new BattlePojoQueryDao(),
                            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        notifyService.notifyBuyRebornSuccess(ownerHeroGuid);

        List<GSToGC.RebornSuccess> ownerMsgs = rebornSuccessMsgs.get(ownerPlayerGuid);
        assertNotNull(ownerMsgs, "英雄本人应收到购买复活成功消息");
        assertEquals(ownerHeroGuid, ownerMsgs.get(ownerMsgs.size() - 1).getGuid());

        assertFalse(rebornSuccessMsgs.containsKey(visiblePlayerGuid), "普通 watcher 不应收到购买复活成功消息");

        List<GSToGC.RebornSuccess> observerMsgs = rebornSuccessMsgs.get(observerPlayerGuid);
        assertNotNull(observerMsgs, "OB watcher 应收到购买复活成功消息");
        assertEquals(ownerHeroGuid, observerMsgs.get(observerMsgs.size() - 1).getGuid());
    }

    private static void registerSkillConfig(BattleSession session, int skillId, int cooldownMs) {
        SkillConfig cfg = new SkillConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillId(skillId);
        cfg.setSkillName("test-skill-" + skillId);
        cfg.setCooldownTime(cooldownMs);
        cfg.setReleaseWay(ReleaseWay.NO_TARGET);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);

        session.getCapabilityBundle().getSkillConfig().addSkillConfig(cfg);
    }
}
