package com.gzc.just.play.last.war.sceneserver.ai.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotHeroBehaviorTreeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotAccess;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotService;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

@DisplayName("RobotAi：BuyItem/Absorb/PrepareSkill 语义对齐")
class RobotBuyItemAbsorbPrepareSkillTest {

    /** 英雄道具槽写入规则的实例承载者。 */
    private static final HeroGoodsSlotAccess HERO_GOODS_SLOT_ACCESS =
        new HeroGoodsSlotService(new ProcessHeroQueryDao(), HeroServices.SERVICE);

    /** 配置 payload 编解码器：SS 侧由 Spring 注入，单测里显式注入 */
    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    private static UnitConfigManager newUnitCfg() {
        UnitConfigManager mgr = new UnitConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", CODEC);
        return mgr;
    }

    private static RobotAiConfigManager newRobotAiCfg() {
        RobotAiConfigManager mgr = new RobotAiConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", CODEC);
        return mgr;
    }

    private final RobotAiConfigManager aiCfg = newRobotAiCfg();

    private static final class RecordingGateway implements BattleMessageGateway {
        private final BattleSession session;

        private final List<Integer> msgIds = new ArrayList<>();

        private byte[] lastBuyGoodsPayload;

        private byte[] lastAbsorbPayload;

        private byte[] lastUseSkillPayload;

        private byte[] lastUseGoodsPayload;

        private byte[] lastGasExplosionPayload;

        private byte[] lastReportAltarPayload;

        private Long lockedTargetAtUseSkill;

        private Long lockedTargetAtUseGoods;

        private RecordingGateway(BattleSession session) {
            this.session = session;
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
            return submitMessage(playerId, messageId, messageBytes, null);
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            msgIds.add(messageId);
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE) {
                lastBuyGoodsPayload = messageBytes;
            }
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE) {
                lastAbsorbPayload = messageBytes;
            }
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE) {
                lastUseSkillPayload = messageBytes;
                lockedTargetAtUseSkill = session.getLockedTarget(playerId);
            }
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE) {
                lastUseGoodsPayload = messageBytes;
                lockedTargetAtUseGoods = session.getLockedTarget(playerId);
            }
            return true;
        }

        public byte[] getLastBuyGoodsPayload() {
            return lastBuyGoodsPayload;
        }

        public byte[] getLastAbsorbPayload() {
            return lastAbsorbPayload;
        }

        public byte[] getLastUseSkillPayload() {
            return lastUseSkillPayload;
        }

        public byte[] getLastUseGoodsPayload() {
            return lastUseGoodsPayload;
        }

        public Long getLockedTargetAtUseSkill() {
            return lockedTargetAtUseSkill;
        }

        public Long getLockedTargetAtUseGoods() {
            return lockedTargetAtUseGoods;
        }
    }

    @Test
    @DisplayName("BuyItem(90002)：按 HeroCfg 购买序列发送 AskBuyGoods(typeid)")
    void buyItemShouldSendAskBuyGoodsWithTypeIdFromHeroCfg() throws Exception {
        // 1) 下发 HeroCfg（仅需要：heroTypeId/技能槽/购买序列）
        int heroTypeId = 1;
        int itemId1 = 555;

        UnitConfigManager unitCfg = newUnitCfg();
        unitCfg.loadHeroCfgList(mockHeroCfgList(heroTypeId, new int[]{0, 0, 0, 0}, new int[]{itemId1, 0}));

        // 2) 配置树：Root(Selector)->BuyItem(Sequence: HasItemToBuy -> BuyItem) + Idle
        //    对齐新的 C++ 组合节点语义：避免在同一 selector 下直接并排多个 action。
        CSToSS.NotifyRobotAICfgList cfg = CSToSS.NotifyRobotAICfgList.newBuilder()
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 1, 0, 0, 0))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 2, 0, 1, 1))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 3, 80003, 2, 2))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 4, 90002, 3, 2))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 5, 90001, 3, 1))
            .build();
        aiCfg.loadRobotAICfgList(cfg);

        BattleComponent component =
            BattleSessions.createComponent(20001L, "buy-item", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        component.configLookupImpl().setUnitConfig(unitCfg);

        long playerGuid = 101L;
        long heroGuid = 1101L;

        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        tree.tick(System.currentTimeMillis());

        assertTrue(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE), "应发送 AskBuyGoods");

        byte[] payload = gateway.getLastBuyGoodsPayload();
        assertNotNull(payload, "AskBuyGoods payload 应存在");
        GCToSS.BuyGoods buy = GCToSS.BuyGoods.parseFrom(payload);
        assertEquals(itemId1, buy.getTypeid(), "typeid 应来自 HeroCfg 购买序列");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("Absorb(90009)：锁定野怪时发送 AskAbsorbMonster(removeid)")
    void absorbShouldSendAskAbsorbMonsterWithRemoveSlot() throws Exception {
        // 配置树：Root(Selector)->Absorb
        CSToSS.NotifyRobotAICfgList cfg = CSToSS.NotifyRobotAICfgList.newBuilder()
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 1, 0, 0, 0))
            .addCfgBytes(cfgBytes(RobotAiConsts.AI_TYPE_MATCH, 2, 90009, 3, 1))
            .build();
        aiCfg.loadRobotAICfgList(cfg);

        BattleComponent component =
            BattleSessions.createComponent(20002L, "absorb", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 201L;
        long heroGuid = 2101L;
        long monsterGuid = 2201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        // 让 slot1(索引=1) 非空，按 C++ 语义应选择 removeid=1
        HeroServices.SERVICE.setAbsorbSlot(hero, 1, 30001, 40001);

        NPC monster = new NPC(monsterGuid, 30001, "M", GameObjectCamp.ALL_ENEMY, 500, 0, 10, 0, 1,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(monster,
            new Position(5, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(monster);
        session.getCapabilityBundle().setLockedTarget(playerGuid, monsterGuid);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        tree.tick(System.currentTimeMillis());

        assertTrue(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE),
            "应发送 AskAbsorbMonster");

        byte[] payload = gateway.getLastAbsorbPayload();
        assertNotNull(payload, "AskAbsorbMonster payload 应存在");
        GCToSS.Absorb absorb = GCToSS.Absorb.parseFrom(payload);
        assertEquals(1, absorb.getRemoveid(), "removeid 应选择最后一个非空槽位（对齐 C++）");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(monsterGuid, "end");
    }

    @Test
    @DisplayName("HasItemToBuy(80003)：应跟随 nextBuyItemIndex 判断购买序列是否还有物品")
    void hasItemToBuyShouldFollowNextBuyItemIndex() {
        int heroTypeId = 9103;
        UnitConfigManager unitCfg = newUnitCfg();
        unitCfg.loadHeroCfgList(
            mockHeroCfgList(heroTypeId, new int[]{0, 0, 0, 0}, new int[]{555, 666, 0}));

        BattleComponent component =
            BattleSessions.createComponent(20003L, "has-item-to-buy", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setUnitConfig(unitCfg);

        long heroGuid = 91031L;
        Hero hero = new Hero(heroGuid, 901L, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);

        RobotHasItemToBuyCondition cond = new RobotHasItemToBuyCondition("HasItemToBuy", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 0), "初始购买序列应有物品可买");

        Memory mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        assertNotNull(mem);
        mem.advanceBuyItemIndex();
        assertEquals(Result.SUCCESS, cond.tick(hero, 0), "推进到第二个物品后仍应可买");

        mem.advanceBuyItemIndex();
        assertEquals(Result.FAILURE, cond.tick(hero, 0), "推进到 0 终止位后应判定无物品可买");

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("HasEmptyAbsorbSlot(80032)：应按 3/7 级槽位规则判断是否还有空槽")
    void hasEmptyAbsorbSlotShouldRespectLevelGate() {
        BattleComponent component =
            BattleSessions.createComponent(20001L, "buy-item", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        long heroGuid = 92031L;
        Hero hero = new Hero(heroGuid, 902L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());

        RobotHasEmptyAbsorbSlotCondition cond = new RobotHasEmptyAbsorbSlotCondition("HasEmptyAbsorbSlot",
            RobotNodeDeps.create());

        hero.setLevel(2);
        assertEquals(Result.FAILURE, cond.tick(hero, 0), "3 级前不应开放吸附槽");

        hero.setLevel(3);
        assertEquals(Result.SUCCESS, cond.tick(hero, 0), "3 级应开放第一吸附槽");

        HeroServices.SERVICE.setAbsorbSlot(hero, 0, 30001, 40001);
        hero.setLevel(6);
        assertEquals(Result.FAILURE, cond.tick(hero, 0), "7 级前占用一个槽后不应再有空槽");

        hero.setLevel(7);
        assertEquals(Result.SUCCESS, cond.tick(hero, 0), "7 级应开放第二吸附槽");

        HeroServices.SERVICE.setAbsorbSlot(hero, 1, 30002, 40002);
        assertEquals(Result.FAILURE, cond.tick(hero, 0), "两个槽都占用后应判定无空槽");
    }

    @Test
    @DisplayName("UseSkill(90003)：parameters[0]=1 时临时锁定自己，释放后恢复旧锁定目标")
    void useSkillShouldTemporarilyLockSelfWhenParam0Is1() throws Exception {

        BattleComponent component =
            BattleSessions.createComponent(20004L, "use-skill-self", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 401L;
        long heroGuid = 4101L;
        long enemyGuid = 4201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 402L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);

        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        // 选一个“可对自己释放/或不需要目标”的技能ID（UseSkill(parameters[0]=1) 需要该前置）
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();
        int skillId = cfgMgr.getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
            .filter(c -> !c.isRequiresTarget() || c.isCanTargetSelf())
            .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
            .findFirst()
            .orElse(0);

        org.junit.jupiter.api.Assumptions.assumeTrue(skillId > 0, "未找到 canTargetSelf/requiresTarget=false 的技能配置，跳过该用例");

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid).setSelectedSkillId(skillId);

        RobotUseSkillAction act = new RobotUseSkillAction("UseSkill", 1, RobotNodeDeps.create());
        assertEquals(Result.RUNNING, act.tick(hero, 0), "释放后应进入 RUNNING（对齐现有 Java 行为）");

        assertTrue(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE), "应发送 AskUseSkill");
        assertEquals(heroGuid, gateway.getLockedTargetAtUseSkill(), "释放瞬间锁定目标应为自己（对齐 C++）");
        assertEquals(enemyGuid, session.getLockedTarget(playerGuid), "释放后应恢复旧锁定目标（对齐 C++）");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("UseSkill(90003)：物品技能应走 AskUseGoods(16390)")
    void useSkillShouldSendAskUseGoodsWhenSkillIsFromGoodsSlot() throws Exception {
        BattleComponent component =
            BattleSessions.createComponent(20005L, "use-goods", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 501L;
        long heroGuid = 5101L;
        long enemyGuid = 5201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 502L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        var cfgMgr = session.getCapabilityBundle().getSkillConfig();
        int goodsSkillId = cfgMgr.getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
            .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
            .findFirst()
            .orElseThrow();

        int goodsPos = 3;
        int goodsTypeId = 835001;
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, goodsPos, goodsTypeId, goodsSkillId, 1);

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid).setSelectedSkillId(goodsSkillId);

        RobotUseSkillAction act = new RobotUseSkillAction("UseSkill", 2, RobotNodeDeps.create());
        assertEquals(Result.RUNNING, act.tick(hero, 0));

        assertTrue(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE), "应发送 AskUseGoods");
        byte[] payload = gateway.getLastUseGoodsPayload();
        assertNotNull(payload, "AskUseGoods payload 应存在");
        GCToSS.UseGoods ug = GCToSS.UseGoods.parseFrom(payload);
        assertEquals(goodsPos, ug.getGoodspos(), "goodspos 应等于技能所在的物品槽位");
        assertEquals(enemyGuid, gateway.getLockedTargetAtUseGoods(), "物品技能对敌释放时应保留敌方锁定目标");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("PrepareSkill(80034)：按 Fury 槽位过滤英雄技能")
    void prepareSkillShouldRespectFurySlotsFromHeroCfg() {
        BattleComponent component =
            BattleSessions.createComponent(20003L, "prepare-skill", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();

        int skillA = cfgMgr.getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
            .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
            .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
            .findFirst()
            .orElseThrow();

        int skillB = cfgMgr.getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillId() != skillA)
            .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
            .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
            .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
            .findFirst()
            .orElseThrow();

        int heroTypeId = 1;
        // 技能槽：[0]=skillA，[2]=skillB
        ReflectionTestUtils.setField(session.getCapabilityBundle().getUnitConfig(), "codec", CODEC);
        session.getCapabilityBundle().getUnitConfig()
            .loadHeroCfgList(mockHeroCfgList(heroTypeId, new int[]{skillA, 0, skillB, 0}, new int[]{0}));

        long playerGuid = 301L;
        long heroGuid = 3101L;
        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        RobotPrepareSkillCondition cond = new RobotPrepareSkillCondition("PrepareSkill", RobotNodeDeps.create());

        // 非 fury：取 slot0/1
        HeroServices.SERVICE.setFuryRunState(hero, false);
        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        assertEquals(Result.SUCCESS, cond.tick(hero, 0));
        var mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        assertNotNull(mem);
        assertTrue(mem.getCandidates().contains(skillA), "非 fury 时应包含 slot0/1 的技能");
        assertFalse(mem.getCandidates().contains(skillB), "非 fury 时不应包含 fury 槽位技能");

        // fury：取 slot2/3
        HeroServices.SERVICE.setFuryRunState(hero, true);
        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        assertEquals(Result.SUCCESS, cond.tick(hero, 0));
        mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        assertNotNull(mem);
        assertTrue(mem.getCandidates().contains(skillB), "fury 时应包含 slot2/3 的技能");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("PrepareSkill(80034)：UnitSkillManagerAccess 非空时仍应合并 HeroCfg/物品/吸附候选并按 skillId 去重")
    void prepareSkillShouldMergeRuntimeHeroGoodsAndAbsorbCandidates() {
        BattleComponent component =
            BattleSessions.createComponent(20007L, "prepare-skill-merged", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();

        int runtimeSkillId = 934101;
        int heroCfgSkillId = 934102;
        int goodsTypeId = 834103;
        int goodsSkillId = 934103;
        int absorbSkillId = 934104;

        cfgMgr.addSkillConfig(mockPrepareSkillConfig(runtimeSkillId, "运行时技能"));
        cfgMgr.addSkillConfig(mockPrepareSkillConfig(heroCfgSkillId, "配置技能"));
        cfgMgr.addSkillConfig(mockPrepareSkillConfig(goodsSkillId, "物品技能"));
        cfgMgr.addSkillConfig(mockPrepareSkillConfig(absorbSkillId, "吸附技能"));

        int heroTypeId = 9341;
        ReflectionTestUtils.setField(session.getCapabilityBundle().getUnitConfig(), "codec", CODEC);
        session.getCapabilityBundle().getUnitConfig().loadHeroCfgList(
            mockHeroCfgList(heroTypeId, new int[]{runtimeSkillId, heroCfgSkillId, 0, 0}, new int[]{0}));

        long playerGuid = 701L;
        long heroGuid = 7101L;
        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, 0, goodsTypeId, goodsSkillId, 1);
        HeroServices.SERVICE.setAbsorbSlot(hero, 0, 30001, absorbSkillId);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        var skillManager = session.getCapabilityBundle().getSkillManager(heroGuid);
        assertNotNull(skillManager, "注册 Hero 后应初始化 UnitSkillManagerAccess");
        skillManager.learnSkill(
            new com.gzc.just.play.last.war.sceneserver.skill.Skill(cfgMgr.getSkillConfig(runtimeSkillId), hero,
                QuerySupport.access()));

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        RobotPrepareSkillCondition cond = new RobotPrepareSkillCondition("PrepareSkill", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 0));

        var mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        assertNotNull(mem);
        assertTrue(
            mem.getCandidates().containsAll(List.of(runtimeSkillId, heroCfgSkillId, goodsSkillId, absorbSkillId)),
            "运行时技能、HeroCfg、物品槽和吸附槽候选都应被合并进本帧候选集");
        assertFalse(mem.getCandidates().contains(goodsTypeId), "物品候选应使用 skillId，而不是 goodsTypeId");
        assertEquals(4, mem.getCandidates().size(), "重复 skillId 应在候选集中去重");

        assertEquals(1L, mem.getCandidates().stream().filter(id -> id == runtimeSkillId).count(),
            "UnitSkillManagerAccess 与 HeroCfg 的重复技能只应保留一份");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("PrepareSkill(80034)：脚本化回城技能(100001)不应进入通用候选")
    void prepareSkillShouldExcludeTransHomeScriptSkill() {
        BattleComponent component =
            BattleSessions.createComponent(20004L, "prepare-skill-transhome", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();

        int transHomeSkillId = 100001;
        com.gzc.just.play.last.war.sceneserver.config.SkillConfig transHomeCfg =
            new com.gzc.just.play.last.war.sceneserver.config.SkillConfig(transHomeSkillId, "脚本回城技能",
                new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                    new SkillTypeService());
        transHomeCfg.setSkillType(com.gzc.just.play.last.war.sceneserver.skill.SkillType.SINGLE_TARGET);
        transHomeCfg.setCooldownTime(0);
        transHomeCfg.setManaCost(0);
        transHomeCfg.setHealthCost(0);
        transHomeCfg.setRequiresTarget(false);
        cfgMgr.addSkillConfig(transHomeCfg);

        int normalSkillId = cfgMgr.getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillId() != transHomeSkillId)
            .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
            .filter(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::isCanTargetEnemy)
            .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
            .findFirst()
            .orElseThrow();

        int heroTypeId = 9303;
        ReflectionTestUtils.setField(session.getCapabilityBundle().getUnitConfig(), "codec", CODEC);
        session.getCapabilityBundle().getUnitConfig().loadHeroCfgList(
            mockHeroCfgList(heroTypeId, new int[]{transHomeSkillId, normalSkillId, 0, 0}, new int[]{0}));

        long playerGuid = 401L;
        long heroGuid = 4101L;
        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        HeroServices.SERVICE.setFuryRunState(hero, false);
        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);

        RobotPrepareSkillCondition cond = new RobotPrepareSkillCondition("PrepareSkill", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 0));

        var mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        assertNotNull(mem);
        assertFalse(mem.getCandidates().contains(transHomeSkillId), "回城脚本技能不应进入通用候选");
        assertTrue(mem.getCandidates().contains(normalSkillId), "普通英雄技能仍应保留在候选中");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("SkillNotCD(80015)+SkillHasCost(80016)：应先按冷却过滤，再按消耗过滤")
    void skillHasCostShouldFilterCandidatesAfterCooldownCheck() {
        BattleComponent component =
            BattleSessions.createComponent(20006L, "skill-has-cost", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();

        int expensiveSkillId = 931601;
        com.gzc.just.play.last.war.sceneserver.config.SkillConfig expensiveSkill =
            new com.gzc.just.play.last.war.sceneserver.config.SkillConfig(expensiveSkillId, "高耗蓝技能",
                new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                    new SkillTypeService());
        expensiveSkill.setSkillType(com.gzc.just.play.last.war.sceneserver.skill.SkillType.SINGLE_TARGET);
        expensiveSkill.setCooldownTime(0);
        expensiveSkill.setManaCost(120);
        expensiveSkill.setHealthCost(0);
        expensiveSkill.setCastRange(200f);
        expensiveSkill.setCanTargetEnemy(true);
        expensiveSkill.setRequiresTarget(true);
        cfgMgr.addSkillConfig(expensiveSkill);

        int affordableSkillId = 931602;
        com.gzc.just.play.last.war.sceneserver.config.SkillConfig affordableSkill =
            new com.gzc.just.play.last.war.sceneserver.config.SkillConfig(affordableSkillId, "低耗蓝技能",
                new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                    new SkillTypeService());
        affordableSkill.setSkillType(com.gzc.just.play.last.war.sceneserver.skill.SkillType.SINGLE_TARGET);
        affordableSkill.setCooldownTime(0);
        affordableSkill.setManaCost(20);
        affordableSkill.setHealthCost(0);
        affordableSkill.setCastRange(200f);
        affordableSkill.setCanTargetEnemy(true);
        affordableSkill.setRequiresTarget(true);
        cfgMgr.addSkillConfig(affordableSkill);

        int heroTypeId = 9316;
        ReflectionTestUtils.setField(session.getCapabilityBundle().getUnitConfig(), "codec", CODEC);
        session.getCapabilityBundle().getUnitConfig().loadHeroCfgList(
            mockHeroCfgList(heroTypeId, new int[]{expensiveSkillId, affordableSkillId, 0, 0}, new int[]{0}));

        long playerGuid = 601L;
        long heroGuid = 6101L;
        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        hero.setCurrentMana(60);

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);

        RobotPrepareSkillCondition prepare = new RobotPrepareSkillCondition("PrepareSkill", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, prepare.tick(hero, 0));

        var mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        assertNotNull(mem);
        assertTrue(mem.getCandidates().contains(expensiveSkillId), "PrepareSkill 后应保留高耗蓝技能候选");
        assertTrue(mem.getCandidates().contains(affordableSkillId), "PrepareSkill 后应保留低耗蓝技能候选");

        RobotSkillNotCdCondition skillNotCd = new RobotSkillNotCdCondition("SkillNotCD", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, skillNotCd.tick(hero, 0));
        assertTrue(mem.getCandidates().contains(expensiveSkillId), "SkillNotCD 只应过滤冷却，不应提前剔除高耗蓝技能");
        assertTrue(mem.getCandidates().contains(affordableSkillId), "SkillNotCD 后低耗蓝技能仍应保留");

        RobotSkillHasCostCondition skillHasCost = new RobotSkillHasCostCondition("SkillHasCost",
            RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, skillHasCost.tick(hero, 0));
        assertFalse(mem.getCandidates().contains(expensiveSkillId), "SkillHasCost 应剔除当前无法支付消耗的技能");
        assertTrue(mem.getCandidates().contains(affordableSkillId), "SkillHasCost 应保留可支付消耗的技能");
        assertEquals(affordableSkillId, mem.getSelectedSkillId(), "应选中通过消耗过滤后的技能");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("SkillHasCost(80016)：currentHealth 等于 healthCost 时仍应保留技能候选")
    void skillHasCostShouldAllowHealthCostEqualCurrentHealth() {
        BattleComponent component =
            BattleSessions.createComponent(20007L, "skill-has-cost-health-equal", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();

        int healthCostSkillId = 931603;
        com.gzc.just.play.last.war.sceneserver.config.SkillConfig healthCostSkill =
            new com.gzc.just.play.last.war.sceneserver.config.SkillConfig(healthCostSkillId, "等血量耗血技能",
                new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                    new SkillTypeService());
        healthCostSkill.setSkillType(com.gzc.just.play.last.war.sceneserver.skill.SkillType.SINGLE_TARGET);
        healthCostSkill.setCooldownTime(0);
        healthCostSkill.setManaCost(0);
        healthCostSkill.setHealthCost(40);
        healthCostSkill.setCastRange(200f);
        healthCostSkill.setCanTargetEnemy(true);
        healthCostSkill.setRequiresTarget(true);
        cfgMgr.addSkillConfig(healthCostSkill);

        int heroTypeId = 9317;
        ReflectionTestUtils.setField(session.getCapabilityBundle().getUnitConfig(), "codec", CODEC);
        session.getCapabilityBundle().getUnitConfig().loadHeroCfgList(
            mockHeroCfgList(heroTypeId, new int[]{healthCostSkillId, 0, 0, 0}, new int[]{0}));

        long playerGuid = 701L;
        long heroGuid = 7101L;
        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);
        hero.setCurrentMana(60);
        hero.setCurrentHealth(40);

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);

        RobotPrepareSkillCondition prepare = new RobotPrepareSkillCondition("PrepareSkill", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, prepare.tick(hero, 0));

        var mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        assertNotNull(mem);
        assertTrue(mem.getCandidates().contains(healthCostSkillId), "PrepareSkill 后应保留耗血技能候选");

        RobotSkillNotCdCondition skillNotCd = new RobotSkillNotCdCondition("SkillNotCD", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, skillNotCd.tick(hero, 0));

        RobotSkillHasCostCondition skillHasCost = new RobotSkillHasCostCondition("SkillHasCost",
            RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, skillHasCost.tick(hero, 0));
        assertTrue(mem.getCandidates().contains(healthCostSkillId), "对齐 C++：currentHealth == healthCost 时技能仍应保留");
        assertEquals(healthCostSkillId, mem.getSelectedSkillId(), "应选中通过等血量边界校验的技能");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("UseSkill(90003)：parameters[0]=1 且无旧锁定时，释放后不应残留 self-lock")

    void useSkillShouldClearTemporarySelfLockWhenNoPreviousTarget() {
        BattleComponent component =
            BattleSessions.createComponent(20008L, "use-skill-self-no-old-lock", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway(session);
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 801L;
        long heroGuid = 8101L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().registerUnit(hero);

        var cfgMgr = session.getCapabilityBundle().getSkillConfig();
        int skillId = cfgMgr.getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillType() != com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK)
            .filter(c -> !c.isRequiresTarget() || c.isCanTargetSelf())
            .mapToInt(com.gzc.just.play.last.war.sceneserver.config.SkillConfig::getSkillId)
            .findFirst()
            .orElse(0);

        org.junit.jupiter.api.Assumptions.assumeTrue(skillId > 0, "未找到 canTargetSelf/requiresTarget=false 的技能配置，跳过该用例");

        assertNull(session.getLockedTarget(playerGuid), "前置条件：初始不应存在锁定目标");

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid).setSelectedSkillId(skillId);

        RobotUseSkillAction act = new RobotUseSkillAction("UseSkill", 1, RobotNodeDeps.create());
        assertEquals(Result.RUNNING, act.tick(hero, 0), "释放后应进入 RUNNING（对齐现有 Java 行为）");

        assertTrue(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE), "应发送 AskUseSkill");
        assertEquals(heroGuid, gateway.getLockedTargetAtUseSkill(), "释放瞬间应临时锁定自己");
        assertNull(session.getLockedTarget(playerGuid), "无旧锁定时，释放后不应残留 self-lock");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    private static com.gzc.just.play.last.war.sceneserver.config.SkillConfig mockPrepareSkillConfig(int skillId,
        String name) {

        com.gzc.just.play.last.war.sceneserver.config.SkillConfig cfg =
            new com.gzc.just.play.last.war.sceneserver.config.SkillConfig(skillId, name,
                new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                    new SkillTypeService());
        cfg.setSkillType(com.gzc.just.play.last.war.sceneserver.skill.SkillType.SINGLE_TARGET);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCastRange(200f);
        cfg.setCanTargetEnemy(true);
        cfg.setRequiresTarget(true);
        return cfg;
    }

    private static CSToSS.NotifyHeroCfgList mockHeroCfgList(int heroTypeId, int[] skillSlots, int[] buyItemsPrefix) {
        SHeroCfg cfg = new SHeroCfg();
        cfg.eOT = heroTypeId;
        cfg.collideRadius = 100;
        for (int i = 0; i < cfg.skillList.length; i++) {
            cfg.skillList[i] = (skillSlots != null && i < skillSlots.length) ? skillSlots[i] : 0;
        }
        for (int i = 0; i < cfg.buyItemList.length; i++) {
            cfg.buyItemList[i] = (buyItemsPrefix != null && i < buyItemsPrefix.length) ? buyItemsPrefix[i] : 0;
        }
        return CSToSS.NotifyHeroCfgList.newBuilder()
            .addCfgBytes(ByteString.copyFrom(CODEC.encode(cfg)))
            .build();
    }

    private static ByteString cfgBytes(int aiType, int id, int modelId, int nodeType, int parentId, int... params) {
        SRobotAICfg cfg = new SRobotAICfg();
        cfg.aiType = aiType;
        cfg.id = id;
        cfg.modelID = modelId;
        cfg.nodeType = nodeType;
        cfg.parentID = parentId;
        for (int i = 0; i < cfg.parameters.length; i++) {
            cfg.parameters[i] = (params != null && i < params.length) ? params[i] : 0;
        }
        return ByteString.copyFrom(CODEC.encode(cfg));
    }
}
