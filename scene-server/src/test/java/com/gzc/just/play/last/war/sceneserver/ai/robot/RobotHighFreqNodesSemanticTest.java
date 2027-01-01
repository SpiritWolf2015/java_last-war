package com.gzc.just.play.last.war.sceneserver.ai.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleTickDispatcher;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.GoodsBuyConfig;
import com.gzc.just.play.last.war.sceneserver.config.GoodsCostType;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotAccess;
import com.gzc.just.play.last.war.sceneserver.process.HeroGoodsSlotService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

@DisplayName("RobotAi：高频节点语义对齐")
class RobotHighFreqNodesSemanticTest {

    /** 英雄道具槽写入规则的实例承载者。 */
    private static final HeroGoodsSlotAccess HERO_GOODS_SLOT_ACCESS =
        new HeroGoodsSlotService(new ProcessHeroQueryDao(), HeroServices.SERVICE);

    /** 配置 payload 编解码器：SS 侧由 Spring 注入，单测里显式注入 */
    private static final ConfigPayloadCodec CODEC = new ConfigPayloadCodec();

    private static RobotAiConfigManager newRobotAiCfg() {
        RobotAiConfigManager mgr = new RobotAiConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", CODEC);
        return mgr;
    }

    private final RobotAiConfigManager aiCfg = newRobotAiCfg();

    private static final class RecordingGateway implements BattleMessageGateway {
        private long lastPlayerId;

        private int lastMessageId;

        private byte[] lastMessageBytes;

        private int submitCount;

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes,
            ChannelHandlerContext ctx) {
            return submitMessage(playerId, messageId, messageBytes);
        }

        @Override
        public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
            this.lastPlayerId = playerId;
            this.lastMessageId = messageId;
            this.lastMessageBytes = messageBytes;
            this.submitCount++;
            return true;
        }
    }

    private static final class TestUnit extends GameUnit {

        private final boolean hero;

        private final boolean soldier;

        private final boolean npc;

        private TestUnit(long objectId,
            GameObjectType type,
            GameObjectCamp camp,
            int maxHealth,
            boolean hero,
            boolean soldier,
            boolean npc) {
            super(objectId, type, camp, maxHealth, 0, 0, 0, 0);
            this.hero = hero;
            this.soldier = soldier;
            this.npc = npc;
        }

        public boolean isHero() {
            return hero;
        }

        public boolean isSoldier() {
            return soldier;
        }

        public boolean isNPC() {
            return npc;
        }
    }

    @Test
    @DisplayName("RobotBtUtil.nowMillis：battle tick 内应优先复用 battle 权威时间")
    void robotNowMillisShouldPreferBattleTickTime() throws Exception {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        var setter = BattleSession.class.getDeclaredMethod("setCurrentBattleTimeMillis", long.class);
        setter.setAccessible(true);
        setter.invoke(session, 1234L);

        Hero hero = new Hero(1401L, 401L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        assertEquals(1234L, RobotBtUtil.nowMillis(session.getCapabilityBundle(), hero));
    }

    @Test
    @DisplayName("PrepareSkill(80034)：每次遍历都应实时重建候选技能列表")
    void prepareSkillShouldRefreshCandidatesEveryTick() {
        BattleComponent component =
            BattleSessions.createComponent(20016L, "robot-prepare-skill-refresh", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 930L;
        long heroGuid = 1930L;
        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        int firstSkillId = 73001;
        SkillConfig first = new SkillConfig(firstSkillId, "first",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        first.setSkillType(SkillType.SINGLE_TARGET);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(first);

        int secondSkillId = 73002;
        SkillConfig second = new SkillConfig(secondSkillId, "second",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        second.setSkillType(SkillType.HEAL);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(second);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        Memory mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, 0, firstSkillId, 1);

        RobotPrepareSkillCondition cond = new RobotPrepareSkillCondition("PrepareSkill", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
        assertTrue(mem.getCandidates().contains(firstSkillId));

        QuerySupport.unitQuery().getBehaviorAccess(hero).clearGoodsSlot(hero, 0);
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, 0, secondSkillId, 1);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
        assertFalse(mem.getCandidates().contains(firstSkillId), "候选列表不应继续复用 800ms 内的旧技能");
        assertTrue(mem.getCandidates().contains(secondSkillId), "应立即看到本帧新的候选技能");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("AutoAttack：不应额外叠加 850ms 节点节流，且应建立自动普攻运行态")
    void autoAttackShouldNotAddNodeCooldown() {
        BattleComponent component =
            BattleSessions.createComponent(20017L, "robot-auto-attack-no-node-cooldown", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 931L;
        long heroGuid = 1931L;
        long enemyGuid = 2931L;
        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        Hero enemy = new Hero(enemyGuid, 993L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        RobotAutoAttackAction action = new RobotAutoAttackAction("AutoAttack", RobotNodeDeps.create());
        assertEquals(Result.RUNNING, action.tick(hero, 16));
        assertEquals(1, gateway.submitCount);
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE, gateway.lastMessageId);
        HeroAiState autoAi = session.heroAiQueryService().getHeroAi(playerGuid);
        assertTrue(autoAi.isAutoAttacking(), "90006 起手后应建立自动普攻运行态");
        assertEquals(enemyGuid, autoAi.getAutoAttackTargetObjGuid());

        assertEquals(Result.RUNNING, action.tick(hero, 16));
        assertEquals(2, gateway.submitCount, "同一短时间窗口内再次 tick 也应继续提交 AskAttack");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("HasTarget(80025)：应在范围内按类型选最近并写入 LockedTarget")
    void hasTargetShouldLockNearestEnemyHero() {

        BattleComponent component =
            BattleSessions.createComponent(20001L, "robot-has-target", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 501L;
        long heroGuid = 1501L;
        long enemyHeroNear = 2601L;
        long enemyHeroFar = 2602L;
        long enemyBuilding = 2701L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero e1 = new Hero(enemyHeroNear, 999L, 2, "E1", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(e1,
            new Position(10, 0, 0));

        Hero e2 = new Hero(enemyHeroFar, 998L, 2, "E2", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(e2,
            new Position(30, 0, 0));

        TestUnit b =
            new TestUnit(enemyBuilding, GameObjectType.BUILDING, GameObjectCamp.CAMP_2, 2000, false, false, true);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(b,
            new Position(5, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(e1);
        session.getCapabilityBundle().registerUnit(e2);
        session.getCapabilityBundle().registerUnit(b);

        // radiusFactor=1 => 100；targetType=2 => 敌方英雄
        RobotHasTargetCondition cond = new RobotHasTargetCondition("HasTarget", 1, 2, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "应能找到敌方英雄");

        Long locked = session.getLockedTarget(playerGuid);
        assertNotNull(locked);
        assertEquals(enemyHeroNear, locked.longValue(), "应锁定最近的敌方英雄");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyHeroNear, "end");
        session.getCapabilityBundle().unregisterUnit(enemyHeroFar, "end");
        session.getCapabilityBundle().unregisterUnit(enemyBuilding, "end");
    }

    @Test
    @DisplayName("EnemyHeroHPLower(80024)：应按 LockedTarget 的 HP% 判定")
    void enemyHeroHpLowerShouldCheckPercent() {
        BattleComponent component =
            BattleSessions.createComponent(20002L, "robot-hp-lower", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 601L;
        long heroGuid = 1601L;
        long enemyGuid = 2601L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        Hero enemy = new Hero(enemyGuid, 999L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        // 注意：registerUnit 会触发 initialize()，会把 currentHealth 重置为 maxHealth；测试里要在注册后再改血量。
        enemy.setCurrentHealth(200);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        RobotEnemyHeroHPLowerCondition cond = new RobotEnemyHeroHPLowerCondition("EnemyHeroHPLower",
            30, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "20% < 30% 应成功");

        enemy.setCurrentHealth(500);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "50% 不应满足 <30%");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("Attacking(80009)：应等价于“普攻技能处于技能态”")
    void attackingShouldFollowNormalAttackSkillState() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1701L, 701L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        RobotAttackingCondition cond = new RobotAttackingCondition("Attacking", RobotNodeDeps.create());

        assertEquals(Result.FAILURE, cond.tick(hero, 16));

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(hero,
            SkillState.USING, 1001, 0);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(hero,
            SkillState.USING, 2002, 0);
        assertEquals(Result.FAILURE, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("BeHurted(80013)：应按时间窗与来源过滤统计受击百分比")
    void beHurtedShouldSumDamageInWindowWithSourceFilter() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero victim = new Hero(1801L, 801L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        // 伪造一个“士兵”攻击者
        TestUnit soldier = new TestUnit(2801L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2, 1000, false, true, false);

        long now = System.currentTimeMillis();

        // 2 秒窗内：累积 60 点伤害 => 6% >= 5%
        QuerySupport.unitQuery().getCombatAccess(victim)
            .takeFinalDamageWithPassive(victim, 60, soldier, false, false, 60, now - 500);

        RobotBeHurtedCondition anySrc = new RobotBeHurtedCondition("BeHurted", 2, 1, 5, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, anySrc.tick(victim, 16));

        // 仅英雄来源：应失败（伤害来自 soldier）
        RobotBeHurtedCondition heroSrc = new RobotBeHurtedCondition("BeHurted", 2, 3, 5, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, heroSrc.tick(victim, 16));

        // 1 秒窗：把一笔旧伤害放在窗外，不应计入
        QuerySupport.unitQuery().getCombatAccess(victim)
            .takeFinalDamageWithPassive(victim, 60, soldier, false, false, 60, now - 2000);
        RobotBeHurtedCondition oneSec = new RobotBeHurtedCondition("BeHurted", 1, 1, 10, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, oneSec.tick(victim, 16), "1 秒窗内仅剩 60 点 => 6% < 10% 应失败");
    }

    @Test
    @DisplayName("NoEnemyHero(80019)：范围内存在敌方英雄则失败，否则成功")
    void noEnemyHeroShouldFailWhenEnemyHeroInRange() {
        BattleComponent component =
            BattleSessions.createComponent(20003L, "robot-no-enemy-hero", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 901L;
        long heroGuid = 1901L;
        long enemyHeroGuid = 2901L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemyHero = new Hero(enemyHeroGuid, 999L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemyHero,
            new Position(20, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemyHero);

        RobotNoEnemyHeroCondition cond = new RobotNoEnemyHeroCondition("NoEnemyHero", 1, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, cond.tick(hero, 16));

        QuerySupport.unitQuery().getCombatAccess(enemyHero).die(enemyHero);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyHeroGuid, "end");
    }

    @Test
    @DisplayName("AcquireTarget：应复用共享 TargetSelectionService 按仇恨规则锁定目标")
    void acquireTargetShouldUseSharedTargetSelectionService() throws Exception {
        BattleComponent component =
            BattleSessions.createComponent(20004L, "robot-acquire-target", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 902L;
        long heroGuid = 1902L;
        long enemyHeroGuid = 2902L;
        long enemyBuildingGuid = 2903L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemyHero = new Hero(enemyHeroGuid, 999L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemyHero,
            new Position(25, 0, 0));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCurrentAttackerObjGuid(enemyHero,
            heroGuid);

        TestUnit enemyBuilding =
            new TestUnit(enemyBuildingGuid, GameObjectType.BUILDING, GameObjectCamp.CAMP_2, 2000, false, false, true);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemyBuilding,
            new Position(5, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemyHero);
        session.getCapabilityBundle().registerUnit(enemyBuilding);

        RobotAcquireTargetAction action = new RobotAcquireTargetAction(
            "AcquireTarget",
            new com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService(
                new com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy(),
                    new CampRelationService(new ProcessGameObjectCampQueryDao())), RobotNodeDeps.create());

        assertEquals(Result.SUCCESS, action.tick(hero, 16));
        assertEquals(playerGuid, gateway.lastPlayerId);
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE, gateway.lastMessageId);
        assertEquals(enemyHeroGuid, GCToSS.LockTar.parseFrom(gateway.lastMessageBytes).getGuid());
    }

    @Test
    @DisplayName("NoEnemy(80026)：范围内存在任意敌方单位则失败")

    void noEnemyShouldFailWhenAnyEnemyInRange() {
        BattleComponent component =
            BattleSessions.createComponent(20004L, "robot-no-enemy", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 902L;
        long heroGuid = 1902L;
        long enemySoldierGuid = 2902L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        TestUnit enemySoldier =
            new TestUnit(enemySoldierGuid, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2, 1000, false, true, false);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemySoldier,
            new Position(30, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemySoldier);

        RobotNoEnemyCondition cond = new RobotNoEnemyCondition("NoEnemy", 1, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, cond.tick(hero, 16));

        QuerySupport.unitQuery().getCombatAccess(enemySoldier).die(enemySoldier);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemySoldierGuid, "end");
    }

    @Test
    @DisplayName("HasAbsorbMonster(80027)：任一吸附槽有怪物即成功")
    void hasAbsorbMonsterShouldCheckAnySlot() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1903L, 903L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        RobotHasAbsorbMonsterCondition cond = new RobotHasAbsorbMonsterCondition("HasAbsorbMonster",
            RobotNodeDeps.create());
        assertEquals(Result.FAILURE, cond.tick(hero, 16));

        HeroServices.SERVICE.setAbsorbSlot(hero, 1, 31001, 7001);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("Absorbing(80033)：技能态运行且锁定野怪时成功")
    void absorbingShouldRequireRunningSkillStateAndLockedWildNpc() {
        BattleComponent component =
            BattleSessions.createComponent(20005L, "robot-absorbing", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 903L;
        long heroGuid = 1904L;
        long monsterGuid = 2904L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        NPC monster = new NPC(monsterGuid, 30001, "M", GameObjectCamp.ALL_ENEMY, 500, 0, 10, 0, 1,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(monster);
        session.getCapabilityBundle().setLockedTarget(playerGuid, monsterGuid);

        RobotAbsorbingCondition cond = new RobotAbsorbingCondition("Absorbing", RobotNodeDeps.create());
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "未进入技能运行态时应失败");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(hero,
            SkillState.USING, 90009, monsterGuid);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "技能运行中且锁定野怪时应成功");

        QuerySupport.unitQuery().getBehaviorAccess(hero).clearSkillSyncState(hero);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "清除技能态后应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(monsterGuid, "end");
    }

    @Test
    @DisplayName("口径 A 对抗：野怪放行，非野怪的敌对 NPC（敌方士兵）仍被拒")
    void absorbingShouldKeepWildMarkAndRejectHostileNonWildNpc() {
        BattleComponent component =
            BattleSessions.createComponent(20012L, "robot-absorb-two-layer", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 916L;
        long heroGuid = 1917L;
        long targetGuid = 2916L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(hero,
            SkillState.USING, 90009, targetGuid);

        RobotAbsorbingCondition cond = new RobotAbsorbingCondition("Absorbing", RobotNodeDeps.create());

        // 野怪标记（ALL_ENEMY）+ 敌对关系同时满足：追加校验恒 true，结果与对齐前一致
        NPC wild = new NPC(targetGuid, 30001, "Wild", GameObjectCamp.ALL_ENEMY, 500, 0, 10, 0, 1,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };
        session.getCapabilityBundle().registerUnit(wild);
        session.getCapabilityBundle().setLockedTarget(playerGuid, targetGuid);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "野怪应放行");
        session.getCapabilityBundle().unregisterUnit(targetGuid, "swap");

        // 与英雄敌对但非野怪标记的 NPC：野怪标记层必须拦下，
        // 防止「仅以 isEnemy 替代野怪标记」的替换口径放行敌方士兵
        for (GameObjectCamp hostileCamp : new GameObjectCamp[] {
            GameObjectCamp.CAMP_2, GameObjectCamp.CAMP_4, GameObjectCamp.CAMP_6}) {
            NPC soldier = new NPC(targetGuid, 30001, "Soldier", hostileCamp, 500, 0, 10, 0, 1,
                session.getCapabilityBundle()) {
                // 匿名内部类
            };
            session.getCapabilityBundle().registerUnit(soldier);
            session.getCapabilityBundle().setLockedTarget(playerGuid, targetGuid);
            assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(soldier, hero),
                "前置：该 NPC 与英雄确为敌对");
            assertEquals(Result.FAILURE, cond.tick(hero, 16),
                "敌对但非野怪标记的 NPC 不得被吸附：" + hostileCamp);
            session.getCapabilityBundle().unregisterUnit(targetGuid, "swap");
        }

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("HasCpForAbsorb(80044)：应按 NPCCfg 真实吸附成本与祭坛翻倍规则判定")
    void hasCpForAbsorbShouldCheckLockedWildNpcAndPersonalCp() {
        BattleComponent component =
            BattleSessions.createComponent(20006L, "robot-has-cp-for-absorb", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 904L;
        long heroGuid = 1905L;
        long monsterGuid = 2905L;

        UnitConfig monsterCfg = new UnitConfig();
        monsterCfg.absorbConsumeCp = 2;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(30002, monsterCfg);

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        NPC monster = new NPC(monsterGuid, 30002, "M", GameObjectCamp.ALL_ENEMY, 500, 0, 10, 0, 1,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(monster);
        session.getCapabilityBundle().setLockedTarget(playerGuid, monsterGuid);

        RobotHasCpForAbsorbCondition cond = new RobotHasCpForAbsorbCondition("HasCpForAbsorb", RobotNodeDeps.create());

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 1);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "个人 CP 低于 NPCCfg 吸附成本应失败");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 2);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "个人 CP 达到基础吸附成本应成功");

        monster.setBelongAltar(7);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 3);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "祭坛归属怪应按翻倍成本判定");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 4);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "满足翻倍后的吸附成本应成功");

        session.getCapabilityBundle().setLockedTarget(playerGuid, 0L);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "无锁定目标应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(monsterGuid, "end");
    }

    @Test
    @DisplayName("HasSelfAltar(80028)：应按己方祭坛与有无怪状态过滤并锁定目标")
    void hasSelfAltarShouldFilterByCampAndAltarMonsterState() {
        BattleComponent component =
            BattleSessions.createComponent(20007L, "robot-has-self-altar", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 905L;
        long heroGuid = 1906L;
        long allyAltarGuid = 2906L;
        long enemyAltarGuid = 2907L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        int altarNpcTypeId = 39001;
        UnitConfig altarCfg = new UnitConfig();
        altarCfg.npcCate = 3;
        altarCfg.npcCateChild = 10;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(altarNpcTypeId, altarCfg);

        NPC enemyAltar =
            new NPC(enemyAltarGuid, altarNpcTypeId, "EnemyAltar", GameObjectCamp.CAMP_2, 1000, 0, 0, 0, 0,
                session.getCapabilityBundle()) {
                // 匿名内部类
            };
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemyAltar,
            new Position(5, 0, 0));

        NPC allyAltar =
            new NPC(allyAltarGuid, altarNpcTypeId, "AllyAltar", GameObjectCamp.CAMP_1, 1000, 0, 0, 0, 0,
                session.getCapabilityBundle()) {
                // 匿名内部类
            };
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(allyAltar,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemyAltar);
        session.getCapabilityBundle().registerUnit(allyAltar);

        RobotHasSelfAltarCondition needHasMonster = new RobotHasSelfAltarCondition("HasSelfAltar",
            1, 2, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, needHasMonster.tick(hero, 16), "己方祭坛无怪时应失败");

        new NpcService(new BattlePojoQueryDao(),
                        new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                            BattleValueFactoryServices.DAO).setHoldNpcState(allyAltar,
                    true,
                31001,
            playerGuid);
        assertEquals(Result.SUCCESS, needHasMonster.tick(hero, 16), "己方祭坛有怪时应成功");
        assertEquals(allyAltarGuid, session.getLockedTarget(playerGuid), "应锁定己方祭坛，不应选敌方祭坛");

        RobotHasSelfAltarCondition needNoMonster = new RobotHasSelfAltarCondition("HasSelfAltar",
            1, 1, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, needNoMonster.tick(hero, 16), "祭坛有怪时，不应满足无怪过滤");

        QuerySupport.unitQuery().getBehaviorAccess(allyAltar).clearHoldNpcState(allyAltar);
        assertEquals(Result.SUCCESS, needNoMonster.tick(hero, 16), "祭坛无怪时应满足无怪过滤");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(allyAltarGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyAltarGuid, "end");
    }

    @Test
    @DisplayName("Random(80029)：阈值极值应稳定命中")
    void randomShouldRespectThresholdAtEdgeValues() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1907L, 906L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        RobotRandomCondition always = new RobotRandomCondition("Random", 0, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, always.tick(hero, 16));

        RobotRandomCondition never = new RobotRandomCondition("Random", 101, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, never.tick(hero, 16));
    }

    @Test
    @DisplayName("LevelBigger(80030)：应按英雄等级门槛判定")
    void levelBiggerShouldCheckHeroLevel() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1908L, 907L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        RobotLevelBiggerCondition cond = new RobotLevelBiggerCondition("LevelBigger", 3);
        assertEquals(Result.FAILURE, cond.tick(hero, 16));

        hero.setLevel(3);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("CpBigger(80031)：应按个人CP门槛判定")
    void cpBiggerShouldCheckPersonalCp() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1909L, 908L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        RobotCpBiggerCondition cond = new RobotCpBiggerCondition("CpBigger", 2);
        assertEquals(Result.FAILURE, cond.tick(hero, 16));

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 2);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("EnemyTargetHpLowerThanHit(80036)：应校验锁定敌方目标血量阈值")
    void enemyTargetHpLowerThanHitShouldCheckLockedEnemyHp() {
        BattleComponent component =
            BattleSessions.createComponent(20008L, "robot-enemy-target-hp-lower", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 909L;
        long heroGuid = 1910L;
        long enemyGuid = 2910L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        Hero enemy = new Hero(enemyGuid, 999L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        RobotEnemyTargetHpLowerThanHitCondition cond =
            new RobotEnemyTargetHpLowerThanHitCondition("EnemyTargetHpLowerThanHit", RobotNodeDeps.create());

        enemy.setCurrentHealth(40);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "目标血量低于普攻阈值应成功");

        enemy.setCurrentHealth(80);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "目标血量高于普攻阈值应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("NotBeHurt(80040)：应按时间窗与来源过滤判定无受伤")
    void notBeHurtShouldCheckDamageWindowAndSourceFilter() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero victim = new Hero(1911L, 910L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        TestUnit soldier = new TestUnit(2911L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2, 1000, false, true, false);

        RobotNotBeHurtCondition condAny = new RobotNotBeHurtCondition("NotBeHurt", 2, 1, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, condAny.tick(victim, 16), "时间窗内无受伤应成功");

        long now = System.currentTimeMillis();
        QuerySupport.unitQuery().getCombatAccess(victim)
            .takeFinalDamageWithPassive(victim, 60, soldier, false, false, 60, now - 200);
        assertEquals(Result.FAILURE, condAny.tick(victim, 16), "时间窗内受伤应失败");

        RobotNotBeHurtCondition condHeroOnly = new RobotNotBeHurtCondition("NotBeHurt", 2, 3, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, condHeroOnly.tick(victim, 16), "仅英雄来源过滤下应视为未受伤");
    }

    @Test
    @DisplayName("SkillTypeCheck(80041)：应过滤候选技能为指定类型")
    void skillTypeCheckShouldFilterPreparedCandidatesByType() {
        BattleComponent component =
            BattleSessions.createComponent(20012L, "robot-skill-type-check", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        long heroGuid = 1912L;
        Hero hero = new Hero(heroGuid, 911L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(911L, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        int singleTargetSkillId = 71001;
        SkillConfig singleTarget = new SkillConfig(singleTargetSkillId, "single",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        singleTarget.setSkillType(SkillType.SINGLE_TARGET);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(singleTarget);

        int healSkillId = 71002;
        SkillConfig heal = new SkillConfig(healSkillId, "heal",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        heal.setSkillType(SkillType.HEAL);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(heal);

        Memory mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        mem.setCandidates(java.util.List.of(singleTargetSkillId, healSkillId), System.currentTimeMillis());

        RobotSkillTypeCheckCondition cond =
            new RobotSkillTypeCheckCondition("SkillTypeCheck", SkillType.HEAL.getCode(), RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
        assertEquals(java.util.List.of(healSkillId), mem.getCandidates(), "应仅保留匹配类型的技能");
        assertEquals(healSkillId, mem.getSelectedSkillId(), "应选择过滤后的首个技能");
    }

    @Test
    @DisplayName("CheckAttackTarget(80043)：当前攻击目标需与LockedTarget一致")
    void checkAttackTargetShouldRequireCurrentAttackTargetEqualsLockedTarget() {
        BattleComponent component =
            BattleSessions.createComponent(20009L, "robot-check-attack-target", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 912L;
        long heroGuid = 1913L;
        long enemyGuid = 2913L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        Hero enemy = new Hero(enemyGuid, 999L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        RobotCheckAttackTargetCondition cond = new RobotCheckAttackTargetCondition("CheckAttackTarget",
            RobotNodeDeps.create());
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "无当前攻击目标应失败");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setCurrentAttackerObjGuid(hero,
            enemyGuid);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "当前攻击目标与锁定目标一致应成功");

        session.getCapabilityBundle().setLockedTarget(playerGuid, 0L);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "无锁定目标应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("FullFury(80035)：应校验非怒气态且怒气值满")
    void fullFuryShouldCheckNotInFuryRunStateAndResourceFull() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1914L, 913L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        RobotFullFuryCondition cond = new RobotFullFuryCondition("FullFury", RobotNodeDeps.create());

        HeroServices.SERVICE.setFuryRunState(hero, false);
        hero.setCurrentMana(100);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "非怒气态且资源满值应成功");

        hero.setCurrentMana(50);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "资源未满应失败");

        hero.setCurrentMana(100);
        HeroServices.SERVICE.setFuryRunState(hero, true);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "怒气运行态应失败");
    }

    @Test
    @DisplayName("HeroInSpring(80039)：应按出生点500半径判定")
    void heroInSpringShouldCheckDistanceToBornPos() {
        BattleComponent component =
            BattleSessions.createComponent(20010L, "robot-hero-in-spring", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 914L;
        long heroGuid = 1915L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().initHeroRuntime(heroGuid, GameObjectCamp.CAMP_1.getCode(),
            hero.getHeroTypeId(), 0, 0, 0);

        RobotHeroInSpringCondition cond = new RobotHeroInSpringCondition("HeroInSpring", RobotNodeDeps.create());

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(100, 0, 0));
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "出生点500范围内应成功");

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(600, 0, 0));
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "超出500范围应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("MonsterType(80042)：应按锁定野怪类型small/big过滤")
    void monsterTypeShouldCheckLockedWildNpcCateChild() {
        BattleComponent component =
            BattleSessions.createComponent(20011L, "robot-monster-type", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 915L;
        long heroGuid = 1916L;
        long smallMonsterGuid = 2914L;
        long bigMonsterGuid = 2915L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        int smallNpcTypeId = 39002;
        UnitConfig smallCfg = new UnitConfig();
        smallCfg.npcCate = 1;
        smallCfg.npcCateChild = 3;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(smallNpcTypeId, smallCfg);

        int bigNpcTypeId = 39003;
        UnitConfig bigCfg = new UnitConfig();
        bigCfg.npcCate = 1;
        bigCfg.npcCateChild = 4;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(bigNpcTypeId, bigCfg);

        NPC small =
            new NPC(smallMonsterGuid, smallNpcTypeId, "Small", GameObjectCamp.ALL_ENEMY, 500, 0, 10, 0, 1,
                session.getCapabilityBundle()) {
                // 匿名内部类
            };
        NPC big = new NPC(bigMonsterGuid, bigNpcTypeId, "Big", GameObjectCamp.ALL_ENEMY, 500, 0, 10, 0, 1,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(small);
        session.getCapabilityBundle().registerUnit(big);

        RobotMonsterTypeCondition smallCond = new RobotMonsterTypeCondition("MonsterType", 1, RobotNodeDeps.create());
        session.getCapabilityBundle().setLockedTarget(playerGuid, smallMonsterGuid);
        assertEquals(Result.SUCCESS, smallCond.tick(hero, 16), "锁定 small 野怪应成功");

        session.getCapabilityBundle().setLockedTarget(playerGuid, bigMonsterGuid);
        assertEquals(Result.FAILURE, smallCond.tick(hero, 16), "锁定 big 野怪不应命中 small 条件");

        RobotMonsterTypeCondition bigCond = new RobotMonsterTypeCondition("MonsterType", 2, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, bigCond.tick(hero, 16), "锁定 big 野怪应成功");

        big.setBelongAltar(1);
        assertEquals(Result.FAILURE, bigCond.tick(hero, 16), "祭坛归属怪不属于 wild 语义，应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(smallMonsterGuid, "end");
        session.getCapabilityBundle().unregisterUnit(bigMonsterGuid, "end");
    }

    @Test
    @DisplayName("GameInStartTime(80001)：应在开局等待窗口内成功，超时失败")
    void gameInStartTimeShouldFollowStartWaitWindow() {
        BattleComponent component =
            BattleSessions.createComponent(20012L, "robot-game-in-start-time", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        long playerGuid = 916L;
        long heroGuid = 1917L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        RobotGameInStartTimeCondition cond = new RobotGameInStartTimeCondition("GameInStartTime",
            RobotNodeDeps.create());
        Memory mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);

        mem.setStartWaitMillis(5000);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "等待窗口内应成功");

        mem.setStartWaitMillis(1);
        try {
            Thread.sleep(5L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail("测试线程被中断", e);
        }
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "等待窗口超时应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("HeroNumLower(80011)：应按半径内敌我英雄数量比较")
    void heroNumLowerShouldCompareFriendAndEnemyHeroCounts() {
        BattleComponent component =
            BattleSessions.createComponent(20013L, "robot-hero-num-lower", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 917L;
        long heroGuid = 1918L;
        long enemy1Guid = 2916L;
        long enemy2Guid = 2917L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero enemy1 = new Hero(enemy1Guid, 999L, 2, "E1", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy1,
            new Position(20, 0, 0));
        Hero enemy2 = new Hero(enemy2Guid, 998L, 2, "E2", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy2,
            new Position(30, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy1);
        session.getCapabilityBundle().registerUnit(enemy2);

        RobotHeroNumLowerCondition cond = new RobotHeroNumLowerCondition("HeroNumLower", 1, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "己方英雄数少于敌方应成功");

        QuerySupport.unitQuery().getCombatAccess(enemy2).die(enemy2);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "敌我数量不再满足 friend<enemy 应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemy1Guid, "end");
        session.getCapabilityBundle().unregisterUnit(enemy2Guid, "end");
    }

    @Test
    @DisplayName("SelfHPLower(80012)：应按自身血量百分比阈值判定")
    void selfHpLowerShouldCheckCurrentHpPercent() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1919L, 918L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        RobotSelfHPLowerCondition cond = new RobotSelfHPLowerCondition("SelfHPLower", 30);

        hero.setCurrentHealth(200);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "20% < 30% 应成功");

        hero.setCurrentHealth(400);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "40% 不应满足 <30%");
    }

    @Test
    @DisplayName("HaveSkillByType(80014)：应按类型白名单过滤候选技能")
    void haveSkillByTypeShouldFilterCandidatesByTargetCate() {
        BattleComponent component =
            BattleSessions.createComponent(20022L, "robot-have-skill-by-type", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        long heroGuid = 1920L;
        Hero hero = new Hero(heroGuid, 919L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        session.getCapabilityBundle().bindPlayerHeroObjGuid(919L, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        int enemySkillId = 72001;
        SkillConfig enemySkill = new SkillConfig(enemySkillId, "enemy",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        enemySkill.setSkillTargetCate(SkillTargetCate.ENEMY);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(enemySkill);

        int teamSkillId = 72002;
        SkillConfig teamSkill = new SkillConfig(teamSkillId, "team",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        teamSkill.setSkillTargetCate(SkillTargetCate.TEAM_MEMBER);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(teamSkill);

        Memory mem = session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid);
        mem.setCandidates(java.util.List.of(enemySkillId, teamSkillId), System.currentTimeMillis());

        RobotHaveSkillByTypeCondition teamCond = new RobotHaveSkillByTypeCondition("HaveSkillByType",
            new int[]{4}, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, teamCond.tick(hero, 16));
        assertEquals(java.util.List.of(teamSkillId), mem.getCandidates(), "type=4 应仅保留团队向技能");

        mem.setCandidates(java.util.List.of(teamSkillId), System.currentTimeMillis());
        RobotHaveSkillByTypeCondition enemyCond = new RobotHaveSkillByTypeCondition("HaveSkillByType",
            new int[]{3}, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, enemyCond.tick(hero, 16), "type=3 在仅 team 技能时应失败");
    }

    @Test
    @DisplayName("HasCpToBuyItem(80004)：应按补差价后的真实购买成本判定个人CP")
    void hasCpToBuyItemShouldCheckRealGoodsCost() {
        BattleComponent component =
            BattleSessions.createComponent(20023L, "robot-has-cp-to-buy-item", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        int heroTypeId = 91001;
        int goodsTypeId = 60001;
        int childGoodsTypeId = 60002;
        UnitConfig heroCfg = new UnitConfig();
        heroCfg.buyItemList = new int[]{goodsTypeId, 0};
        session.getCapabilityBundle().getUnitConfig().registerHeroConfig(heroTypeId, heroCfg);

        GoodsBuyConfig goodsCfg = new GoodsBuyConfig();
        goodsCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        goodsCfg.cpCost = 4;
        goodsCfg.downChild1Type = childGoodsTypeId;
        session.getCapabilityBundle().getUnitConfig().registerGoodsBuyConfig(goodsTypeId, goodsCfg);

        GoodsBuyConfig childCfg = new GoodsBuyConfig();
        childCfg.cpCostType = GoodsCostType.PERSONAL.getCode();
        childCfg.cpCost = 1;
        session.getCapabilityBundle().getUnitConfig().registerGoodsBuyConfig(childGoodsTypeId, childCfg);

        Hero hero = new Hero(1921L, 920L, heroTypeId, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(hero);
        HERO_GOODS_SLOT_ACCESS.setGoodsSlot(hero, 0, childGoodsTypeId, 1);
        RobotHasCpToBuyItemCondition cond = new RobotHasCpToBuyItemCondition("HasCpToBuyItem", RobotNodeDeps.create());

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 2);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "个人 CP 低于补差价后的真实成本应失败");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 3);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "已有子件时，应按补差价后的真实成本成功");

        session.getCapabilityBundle().unregisterUnit(1921L, "end");
    }

    @Test
    @DisplayName("Restrain(80008)：应按 rooted 状态判定")
    void restrainShouldFollowRootedState() {
        BattleComponent component =
            BattleSessions.createComponent(20000L, "robot-battle-now", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        Hero hero = new Hero(1922L, 921L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        RobotRestrainCondition cond = new RobotRestrainCondition("Restrain");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setRooted(hero, false, 0L);
        assertEquals(Result.FAILURE, cond.tick(hero, 16));

        new GameUnitWriteDao(new SkillStateAccessImpl()).setRooted(hero, true,
            System.currentTimeMillis() + 3000L);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("FriendHeroHurted(80020)：应锁定最近伤害友军的敌方英雄")
    void friendHeroHurtedShouldLockEnemyHeroAttacker() {
        BattleComponent component =
            BattleSessions.createComponent(20014L, "robot-friend-hero-hurted", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 922L;
        long heroGuid = 1923L;
        long friendGuid = 2921L;
        long enemyGuid = 3921L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        Hero friend = new Hero(friendGuid, 923L, 1, "F", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(friend,
            new Position(20, 0, 0));
        Hero enemy = new Hero(enemyGuid, 924L, 2, "E", "p", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(30, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(friend);
        session.getCapabilityBundle().registerUnit(enemy);

        QuerySupport.unitQuery().getCombatAccess(friend).takeFinalDamageWithPassive(friend, 80, enemy, false,
            false, 80,
            System.currentTimeMillis() - 200L);

        RobotFriendHeroHurtedCondition cond = new RobotFriendHeroHurtedCondition("FriendHeroHurted",
            1, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16));
        assertEquals(enemyGuid, session.getLockedTarget(playerGuid));

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(friendGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("EnemyHeroAttackFriendHero(80021)：应判定攻击友军的敌方英雄进入观察圈")
    void enemyHeroAttackFriendHeroShouldCheckWatcherRadius() {
        BattleComponent component =
            BattleSessions.createComponent(20015L, "robot-enemy-hero-attack-friend", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 925L;
        long heroGuid = 1924L;
        long friendGuid = 2922L;
        long enemyGuid = 3922L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        Hero friend = new Hero(friendGuid, 926L, 1, "F", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(friend,
            new Position(150, 0, 0));
        Hero enemy = new Hero(enemyGuid, 927L, 2, "E", "p", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(50, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(friend);
        session.getCapabilityBundle().registerUnit(enemy);

        QuerySupport.unitQuery().getCombatAccess(friend).takeFinalDamageWithPassive(friend, 60, enemy, false,
            false, 60,
            System.currentTimeMillis() - 150L);

        RobotEnemyHeroAttackFriendHeroCondition cond =
            new RobotEnemyHeroAttackFriendHeroCondition("EnemyHeroAttackFriendHero", 1, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "敌方攻击者在观察圈内应成功");

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(300, 0, 0));
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "攻击者移出观察圈应失败");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(friendGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("HasTarget(80025)：旧锁定超出范围时应切到范围内最近目标")
    void hasTargetShouldSwitchFromOutOfRangeLockedTargetToNearestInRangeEnemyHero() {
        BattleComponent component =
            BattleSessions.createComponent(20018L, "robot-has-target-switch", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 932L;
        long heroGuid = 1932L;
        long farEnemyGuid = 2932L;
        long nearEnemyGuid = 2933L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero farEnemy = new Hero(farEnemyGuid, 998L, 2, "Far", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(farEnemy,
            new Position(150, 0, 0));

        Hero nearEnemy = new Hero(nearEnemyGuid, 997L, 2, "Near", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(nearEnemy,
            new Position(20, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(farEnemy);
        session.getCapabilityBundle().registerUnit(nearEnemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, farEnemyGuid);

        RobotHasTargetCondition cond = new RobotHasTargetCondition("HasTarget", 1, 2, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "范围内存在候选敌方英雄时应成功");
        assertEquals(nearEnemyGuid, session.getLockedTarget(playerGuid), "旧锁定超出范围时应切到范围内最近目标");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(farEnemyGuid, "end");
        session.getCapabilityBundle().unregisterUnit(nearEnemyGuid, "end");
    }

    @Test
    @DisplayName("HasTarget(80025)：旧锁定仍合法但不是最近时也应切到最近目标")
    void hasTargetShouldReplaceStillValidLockedTargetWhenNearerCandidateExists() {
        BattleComponent component =
            BattleSessions.createComponent(20022L, "robot-has-target-reselect-nearest", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 936L;
        long heroGuid = 1936L;
        long lockedEnemyGuid = 2936L;
        long nearerEnemyGuid = 2937L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));

        Hero lockedEnemy = new Hero(lockedEnemyGuid, 994L, 2, "Locked", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(lockedEnemy,
            new Position(60, 0, 0));

        Hero nearerEnemy = new Hero(nearerEnemyGuid, 993L, 2, "Nearer", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(nearerEnemy,
            new Position(20, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(lockedEnemy);
        session.getCapabilityBundle().registerUnit(nearerEnemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, lockedEnemyGuid);

        RobotHasTargetCondition cond = new RobotHasTargetCondition("HasTarget", 1, 2, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "范围内存在候选敌方英雄时应成功");
        assertEquals(nearerEnemyGuid, session.getLockedTarget(playerGuid), "即使旧锁定仍合法，也应切到最近目标");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(lockedEnemyGuid, "end");
        session.getCapabilityBundle().unregisterUnit(nearerEnemyGuid, "end");
    }

    @Test
    @DisplayName("SkillOutDist(80022)：应按已选技能施法距离判定是否需要追击")
    void skillOutDistShouldFollowSelectedSkillCastRange() {
        BattleComponent component =
            BattleSessions.createComponent(20019L, "robot-skill-out-dist", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();

        long playerGuid = 933L;
        long heroGuid = 1933L;
        long enemyGuid = 2934L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        Hero enemy = new Hero(enemyGuid, 996L, 2, "Enemy", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        int skillId = 74001;
        SkillConfig cfg = new SkillConfig(skillId, "range-check",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setCastRange(15f);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(cfg);

        session.getCapabilityBundle().robotSkillMemoryStore().clear(heroGuid);
        session.getCapabilityBundle().robotSkillMemoryStore().of(heroGuid).setSelectedSkillId(skillId);

        RobotSkillOutDistCondition cond = new RobotSkillOutDistCondition("SkillOutDist", 0, RobotNodeDeps.create());
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "进入施法距离后不应继续追击");

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(30, 0, 0));
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "超出施法距离时应驱动追击分支");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("MoveToTarget：应向 LockedTarget 当前位置发送 AskMovePos")
    void moveToLockedTargetShouldSendAskMovePosToLockedTargetPosition() throws Exception {
        BattleComponent component =
            BattleSessions.createComponent(20020L, "robot-move-to-target", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 934L;
        long heroGuid = 1934L;
        long enemyGuid = 2935L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        Hero enemy = new Hero(enemyGuid, 995L, 2, "Enemy", "e", GameObjectCamp.CAMP_2, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(18.5f, 0, 40.5f));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        RobotMoveToLockedTargetAction action = new RobotMoveToLockedTargetAction("MoveToTarget",
            RobotNodeDeps.create());
        assertEquals(Result.RUNNING, action.tick(hero, 16), "存在有效锁定目标时应进入追击移动");
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, gateway.lastMessageId);

        GCToSS.MoveTar move = GCToSS.MoveTar.parseFrom(gateway.lastMessageBytes);
        assertEquals(18.5f, move.getPos().getX());
        assertEquals(40.5f, move.getPos().getZ());

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("TransHome(80010/90004)：应固定使用脚本常量技能")
    void transHomeNodesShouldUseFixedScriptSkillId() throws Exception {
        BattleComponent component =
            BattleSessions.createComponent(20021L, "robot-trans-home", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);

        long playerGuid = 935L;
        long heroGuid = 1935L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        RobotTransHomeCondition cond = new RobotTransHomeCondition("TransHome", RobotNodeDeps.create());
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "未进入回城技能态前应失败");

        RobotTransHomeAction action = new RobotTransHomeAction("TransHome", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, action.tick(hero, 16), "回城动作应发起 AskUseSkill");
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, gateway.lastMessageId);
        assertEquals(RobotAiConstants.TRANS_HOME_SKILL_ID,
            GCToSS.UseSkill.parseFrom(gateway.lastMessageBytes).getSkillid());

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(hero,
            SkillState.USING,
            RobotAiConstants.TRANS_HOME_SKILL_ID, 0);
        assertEquals(Result.SUCCESS, cond.tick(hero, 16), "运行中的回城技能应命中 TransHome 条件");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(hero,
            SkillState.USING,
            RobotAiConstants.TRANS_HOME_SKILL_ID + 1, 0);
        assertEquals(Result.FAILURE, cond.tick(hero, 16), "其他技能运行态不应误判为回城");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
    }

    @Test
    @DisplayName("MoveByPath(90005)：到达当前路点后应在 heartbeat 中推进到下一个路点")
    void moveByPathShouldAdvanceToNextNodeDuringHeartbeat() throws Exception {
        aiCfg.clear();
        aiCfg.loadRobotAIPathCfgList(CSToSS.NotifyRobotAIPathCfgList.newBuilder()
            .addCfgBytes(pathBytes(1, 1, 1, 1, 10f, 0f, 0f))
            .addCfgBytes(pathBytes(2, 1, 1, 1, 20f, 0f, 0f))
            .build());

        BattleComponent component =
            BattleSessions.createComponent(20023L, "robot-move-by-path-heartbeat", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        RecordingGateway gateway = new RecordingGateway();
        ((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway())
            .bindMessageGateway(gateway);
        component.configLookupImpl().setRobotAiConfig(aiCfg);
        session.setMapId(1);

        long playerGuid = 937L;
        long heroGuid = 1937L;
        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(10, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().initHeroRuntime(heroGuid, GameObjectCamp.CAMP_1.getCode(), 1, 0, 0, 0);
        // 按路径移动是机器人 AI 状态：需先标记玩家为 AI，英雄才会升级为机器人 AI 组件
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        session.getCapabilityBundle().setMoveByPath(playerGuid, 0, 0, true, 100L);

        // phase facade 已归位到 dispatcher，驱动入口改为装配的 tick 分发对象。
        var dispatcherField = BattleSession.class.getDeclaredField("tickDispatcher");
        dispatcherField.setAccessible(true);
        BattleTickDispatcher tickDispatcher = (BattleTickDispatcher) dispatcherField.get(session);
        tickDispatcher.dispatchUnitTick(200L, 50L);

        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, gateway.lastMessageId, "到达当前路点后应继续下发下一路点移动");
        GCToSS.MoveTar move = GCToSS.MoveTar.parseFrom(gateway.lastMessageBytes);
        assertEquals(20f, move.getPos().getX());
        assertEquals(0f, move.getPos().getZ());
HeroRobotAiState robotAi = (HeroRobotAiState) session.heroAiQueryService().getHeroAi(playerGuid);
        assertTrue(robotAi.isMovingByPath(), "推进后应保留新的 MoveByPath 运行态");
        assertEquals(1, robotAi.getNodeIndex(), "运行态应推进到下一路点");
        assertEquals(200L, robotAi.getPathMoveIssueMillis());

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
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
