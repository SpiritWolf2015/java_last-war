package com.gzc.just.play.last.war.sceneserver.ai.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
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
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

@DisplayName("RobotAi：技能决策链最小闭环")
class RobotSkillSelectionTest {

    /** 配置 payload 编解码器：SS 侧由 Spring 注入，单测里显式注入 */
    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    private static RobotAiConfigManager newRobotAiCfg() {
        RobotAiConfigManager mgr = new RobotAiConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", CODEC);
        return mgr;
    }

    private final RobotAiConfigManager aiCfg = newRobotAiCfg();

    private static final class RecordingGateway implements BattleMessageGateway {
        private final List<Integer> msgIds = new ArrayList<>();

        private final List<Integer> useSkillIds = new ArrayList<>();

        private byte[] lastMessageBytes;

        private int lastMessageId;

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
            return submitMessage(playerId, messageId, messageBytes, null);
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            lastMessageId = messageId;
            lastMessageBytes = messageBytes;
            msgIds.add(messageId);
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE && messageBytes != null) {
                try {
                    GCToSS.UseSkill msg = GCToSS.UseSkill.parseFrom(messageBytes);
                    useSkillIds.add(msg.getSkillid());
                } catch (Exception ignore) {
                    // ignore
                }
            }
            return true;
        }
    }

    @Test
    @DisplayName("PrepareSkill->NotCD->InDist->UseSkill：满足条件时会发 AskUseSkill")
    void shouldSendAskUseSkillWhenHasEnemyAndSkillAvailable() {
        aiCfg.clear();
        BattleComponent component =
            BattleSessions.createComponent(991L, "robot-skill", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 101L;
        long heroGuid = 1101L;
        long enemyGuid = 2201L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 202L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);

        // 为英雄注入一个“可对敌释放且距离足够”的技能，保证 PrepareSkill 的候选表来自 UnitSkillManagerAccess（对齐 C++）。
        var cfgMgr = session.getCapabilityBundle().getSkillConfig();
        var all = cfgMgr.getAllSkillConfigs();
        assertTrue(all != null && !all.isEmpty(), "测试前置：SkillConfigManager 应已加载技能配置");

        int injectedSkillId = all.values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillType() != SkillType.NORMAL_ATTACK)
            .filter(c -> c.getSkillId() != RobotAiConstants.TRANS_HOME_SKILL_ID)
            .filter(SkillConfig::isCanTargetEnemy)
            .filter(c -> c.getCastRange() <= 0f || c.getCastRange() >= 10f)
            .mapToInt(SkillConfig::getSkillId)
            .findFirst()
                        .orElseThrow(() -> new IllegalStateException("No skill config available for test (requires enemy-castable, castRange>=10 or unlimited)"));

        var sm = session.getCapabilityBundle().getSkillManager(heroGuid);
        assertTrue(sm != null, "UnitSkillManagerAccess 应存在");
        sm.ensureSkill(injectedSkillId);

        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        tree.tick(System.currentTimeMillis());

        boolean sent = gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE);
        assertTrue(sent, "应发送 AskUseSkill 输入消息");
        assertTrue(gateway.useSkillIds.stream().anyMatch(id -> id == injectedSkillId), "UseSkill.skillid 应等于注入的技能 ID");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("fallback 树：低血且无敌时应优先走 TransHome")
    void fallbackTreeShouldTransHomeBeforeOtherCombatBranchesWhenLowHpAndNoEnemy() throws Exception {
        aiCfg.clear();
        BattleComponent component =
            BattleSessions.createComponent(994L, "robot-fallback-trans-home", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 201L;
        long heroGuid = 2101L;

        Hero hero = new Hero(heroGuid, playerGuid, 990001, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        hero.setCurrentHealth(200);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        assertEquals(Result.SUCCESS, tree.tick(System.currentTimeMillis()));
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, gateway.lastMessageId, "低血且无敌时应优先回城");
        assertEquals(RobotAiConstants.TRANS_HOME_SKILL_ID,
            GCToSS.UseSkill.parseFrom(gateway.lastMessageBytes).getSkillid(),
            "回城分支应固定使用脚本回城技能");
        assertFalse(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE),
            "命中 TransHome 时不应改走路径撤退");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("fallback 树：低血但周围有敌时应优先走 MoveByPath 撤退而不是继续放技能")
    void fallbackTreeShouldRetreatByPathBeforeCastingWhenLowHpAndEnemyStillNearby() throws Exception {
        loadRetreatPathCfg();
        BattleComponent component =
            BattleSessions.createComponent(995L, "robot-fallback-retreat-path", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        session.setMapId(1);

        long playerGuid = 202L;
        long heroGuid = 2102L;
        long enemyGuid = 2202L;
        int skillId = 75101;

        Hero hero = new Hero(heroGuid, playerGuid, 990002, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(20, 0, 0));

        Hero enemy = new Hero(enemyGuid, 302L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(25, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        hero.setCurrentHealth(200);
        ensureEnemySkill(session, heroGuid, skillId, 40f);
        // 按路径移动是机器人 AI 状态：需先标记玩家为 AI，英雄才会升级为机器人 AI 组件
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        assertEquals(Result.RUNNING, tree.tick(System.currentTimeMillis()));
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, gateway.lastMessageId, "低血且附近有敌时应优先路径撤退");
        GCToSS.MoveTar move = GCToSS.MoveTar.parseFrom(gateway.lastMessageBytes);
        assertEquals(10f, move.getPos().getX(), 1e-3, "mode=2 应沿回撤路径退向上一节点");
        assertTrue(session.heroAiQueryService().isMovingByPath(playerGuid), "应建立持续 MoveByPath 运行态");
        assertFalse(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE), "撤退优先级应高于继续施法");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("fallback 树：技能已准备但超距时应先追击锁定目标")
    void fallbackTreeShouldChaseLockedTargetWhenPreparedSkillIsOutOfRange() throws Exception {
        aiCfg.clear();
        BattleComponent component =
            BattleSessions.createComponent(996L, "robot-fallback-skill-chase", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 203L;
        long heroGuid = 2103L;
        long enemyGuid = 2203L;
        int skillId = 75102;

        Hero hero = new Hero(heroGuid, playerGuid, 990003, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 303L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(30, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        ensureEnemySkill(session, heroGuid, skillId, 15f);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);
        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        assertEquals(Result.RUNNING, tree.tick(System.currentTimeMillis()));
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, gateway.lastMessageId, "技能超距时应进入追击分支而不是直接放技能");
        GCToSS.MoveTar move = GCToSS.MoveTar.parseFrom(gateway.lastMessageBytes);
        assertEquals(30f, move.getPos().getX(), 1e-3);
        assertEquals(skillId,
            session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid).getSelectedSkillId(),
                "PrepareSkill 链应保留本轮选中的技能");
        assertFalse(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE),
            "超距追击阶段不应提前提交 AskUseSkill");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
    }

    @Test
    @DisplayName("fallback 树：处于自动普攻运行态时应优先续打而不是转入追击移动")
    void fallbackTreeShouldContinueAutoAttackBeforeChasingLockedTarget() {
        aiCfg.clear();
        BattleComponent component =
            BattleSessions.createComponent(997L, "robot-fallback-auto-attack", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 204L;
        long heroGuid = 2104L;
        long enemyGuid = 2204L;

        Hero hero = new Hero(heroGuid, playerGuid, 990004, "H", "p", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 304L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(30, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);
        session.getCapabilityBundle().setAutoAttack(playerGuid, enemyGuid, System.currentTimeMillis());

                BehaviorTree tree = new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
            HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())).createForHero(hero);
        assertEquals(Result.RUNNING, tree.tick(System.currentTimeMillis()));
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE, gateway.lastMessageId, "自动普攻运行态应优先续打，不应改走追击移动");
        assertFalse(gateway.msgIds.contains(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE),
            "续打分支命中后不应再落到 MoveToLockedTarget");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    private static void ensureEnemySkill(BattleSession session, long heroGuid, int skillId, float castRange) {
        SkillConfig cfg = new SkillConfig(skillId, "test-skill-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setSkillTargetCate(SkillTargetCate.ENEMY);
        cfg.setAffectHero(true);
        cfg.setCastRange(castRange);
        cfg.setCooldownTime(0);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(cfg);

        var sm = session.getCapabilityBundle().getSkillManager(heroGuid);
        assertNotNull(sm, "UnitSkillManagerAccess 应存在");
        sm.ensureSkill(skillId);
    }

    private void loadRetreatPathCfg() {
        aiCfg.clear();
        aiCfg.loadRobotAIPathCfgList(CSToSS.NotifyRobotAIPathCfgList.newBuilder()
            .addCfgBytes(pathBytes(1, 1, 1, 1, 10f, 0f, 0f))
            .addCfgBytes(pathBytes(2, 1, 1, 1, 20f, 0f, 0f))
            .build());
    }

    private static ByteString pathBytes(int id, int mapId, int campId, int pathId, float x, float y, float z) {
        SRobotAIPathCfg cfg = new SRobotAIPathCfg();
        cfg.id = id;
        cfg.mapID = mapId;
        cfg.campID = campId;
        cfg.pathID = pathId;
        cfg.x = x;
        cfg.y = y;
        cfg.z = z;
        return ByteString.copyFrom(CODEC.encode(cfg));
    }
}
