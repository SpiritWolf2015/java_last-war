package com.gzc.just.play.last.war.sceneserver.passive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.ReplaceType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveSkillConfigQueryDao;

@DisplayName("被动技能系统测试")
class PassiveSkillSystemTest {

    /** 测试用 NPC：被动回生只对 NPC 生效，需要一个真正的 NPC 子类实例。 */
    static final class TestNpc extends com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC {

        TestNpc(long objectId, BattleSession session) {
            super(objectId, 21001, "test-npc", GameObjectCamp.CAMP_1, 1000, 200, 100, 50, 100,
                session.getCapabilityBundle());
        }
    }

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed,
            BattleSession session) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed,
                session.getCapabilityBundle());
        }

        public boolean isHero() {
            return getObjectType() == GameObjectType.HERO;
        }

        public boolean isNPC() {
            GameObjectType t = getObjectType();
            return t == GameObjectType.MONSTER || t == GameObjectType.NPC || t == GameObjectType.BUILDING;
        }

        public boolean isSoldier() {
            return getObjectType() == GameObjectType.SOLDIER;
        }
    }

    /** 图构造 session + 三处 spy 录制的承载者，替代原先覆写根对象的录制子类。 */
    private static final class Recording {
        private final BattleSession session;

        private final java.util.List<Integer> triggeredEffectIds = new java.util.ArrayList<>();

        private final java.util.List<Integer> releasedPassiveSkillIds = new java.util.ArrayList<>();

        private final java.util.List<Integer> releasedPassiveTimeLeft = new java.util.ArrayList<>();

        private final java.util.List<Integer> cpSnapshots = new java.util.ArrayList<>();

        private final PassiveSkillManager pm;

        private Recording(long battleId, String battleName) {
            session = BattleSessions.create(battleId, battleName);
            BattleCapabilityBundle bundle = session.getCapabilityBundle();
            pm = new PassiveSkillManager(bundle, bundle, bundle, bundle, QuerySupport.unitQuery(),
                new PassiveSkillConfigService(), new ProcessPassiveSkillConfigQueryDao(),
                    new ProcessGameUnitQueryDao());
            // 效果链录制与 PassiveSkillManager 替换经同一处后置 bind 完成。
            BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
            doAnswer(invocation -> {
                triggeredEffectIds.addAll(invocation.getArgument(0));
                return null;
            }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            BattleNotifyGatewayImpl notifySpy = spy(session.getNotifyGateway());
            doAnswer(invocation -> {
                releasedPassiveSkillIds.add(invocation.getArgument(1));
                releasedPassiveTimeLeft.add(invocation.getArgument(2));
                return null;
            }).when(notifySpy).notifyPassitiveSkillRelease(anyLong(), anyInt(), anyInt());
            doAnswer(invocation -> {
                cpSnapshots.add(invocation.getArgument(1));
                return null;
            }).when(notifySpy).notifyCurCp(anyLong(), anyInt(), anyInt());
            ((BattleNotifyGatewayHandle) bundle.getNotifyGateway()).bindNotifyGateway(notifySpy);
            ((BattleEffectChainAccessImpl) bundle.getEffectChain()).bindDependencies(
                facadeSpy, bundle, pm, bundle.getSightSystem(), bundle.getUnitFactory(),
                bundle.getAiFactory(), bundle.getEffectFactory());
        }
    }

    private Recording rec;

    private BattleSession session;

    private PassiveSkillManager pm;

    private PassiveSkillConfigManager cfgMgr;

    private TestGameUnit owner;

    private TestGameUnit target;

    @BeforeEach
    void setUp() {
        rec = new Recording(1L, "test");
        session = rec.session;
        pm = rec.pm;
        cfgMgr = session.getCapabilityBundle().getPassiveSkillConfig();
        cfgMgr.clearAll();

        owner = new TestGameUnit(1001L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 100, 50, 100, session);
        target = new TestGameUnit(2001L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 800, 150, 80, 40, 80, session);
        QuerySupport.unitQuery().getCombatAccess(owner).initialize(owner);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
    }

    @Test
    @DisplayName("BloodSeek：按 para1 千分比吸血")
    void bloodSeekShouldHealOwnerByDamagePercent() {
        int passiveId = 9001;

        PassiveEffectConfig pe = new PassiveEffectConfig();
        pe.setEffectId(1);
        pe.setType(PassiveEffectType.BLOOD_SEEK);
        pe.setBase(0);
        new PassiveEffectConfigService().setPercentPermille(pe, 100); // 10%
        new PassiveEffectConfigService().setTargetMaxHpPercentPermille(pe, 0);
        new PassiveEffectConfigService().setSelfMaxHpPercentPermille(pe, 0);

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.SKILL_HURT);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        new PassiveSkillConfigService().setCooldownMs(cfg, 0);
        new PassiveSkillConfigService().addPassiveEffect(cfg, pe);
        cfgMgr.register(cfg);

        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        QuerySupport.unitQuery().getCombatAccess(owner).takeFinalDamage(owner, 500, target);
        int before = owner.getCurrentHealth();

        pm.trigger(owner, PassiveSkillTriggerType.SKILL_HURT, target, 500, 0, 0, now);

        assertEquals(before + 50, owner.getCurrentHealth());
    }

    @Test
    @DisplayName("Rebound：按 para1 千分比反弹伤害给触发目标")
    void reboundShouldDamageTriggerTarget() {
        int passiveId = 9002;

        PassiveEffectConfig pe = new PassiveEffectConfig();
        pe.setEffectId(1);
        pe.setType(PassiveEffectType.REBOUND);
        pe.setBase(0);
        new PassiveEffectConfigService().setPercentPermille(pe, 1000); // 100%
        new PassiveEffectConfigService().setTargetMaxHpPercentPermille(pe, 0);
        new PassiveEffectConfigService().setSelfMaxHpPercentPermille(pe, 0);

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.HURTED);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        new PassiveSkillConfigService().addPassiveEffect(cfg, pe);
        cfgMgr.register(cfg);

        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        int before = target.getCurrentHealth();
        pm.trigger(owner, PassiveSkillTriggerType.HURTED, target, 120, 0, 0, now);

        assertTrue(target.getCurrentHealth() < before);
        assertEquals(before - 120, target.getCurrentHealth());
    }

    @Test
    @DisplayName("Relive：死亡后等待一段时间复活到 base+percent*Max")
    void reliveShouldReviveAfterDelayToConfiguredHpMp() {
        int passiveId = 9003;

        PassiveEffectConfig pe = new PassiveEffectConfig();
        pe.setEffectId(1);
        pe.setType(PassiveEffectType.RELIVE);
        new PassiveEffectConfigService().setWaitMillis(pe, 200);
        new PassiveEffectConfigService().setHpBase(pe, 100);
        new PassiveEffectConfigService().setHpPercentPermille(pe, 500); // 50%
        new PassiveEffectConfigService().setMpBase(pe, 0);
        new PassiveEffectConfigService().setMpPercentPermille(pe, 500); // 50%

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.DIE);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        cfg.setEffectWhenDead(true); // 死亡后仍允许触发
        new PassiveSkillConfigService().addPassiveEffect(cfg, pe);
        cfgMgr.register(cfg);

        long now = 1000;

        // 对齐 C++ CSSPassiveEffect_Relive::Trigger（SSPassitiveEffect_Relive.cpp:19-23）：
        // 只有 NPC 进入回生态并被这个被动效果复活；英雄的复活走 AskRebornHero。
        GameUnit npcOwner = new TestNpc(3001L, session);
        QuerySupport.unitQuery().getCombatAccess(npcOwner).initialize(npcOwner);

        pm.addPassiveSkill(npcOwner, passiveId, now);

        // 击杀 npcOwner
        QuerySupport.unitQuery().getCombatAccess(npcOwner).takeFinalDamage(npcOwner, 2000, target);
        assertTrue(npcOwner.isDead());

        pm.trigger(npcOwner, PassiveSkillTriggerType.DIE, target, 0, 0, 0, now);
        assertTrue(npcOwner.isReliving(), "NPC SHALL 进入回生态");

        // 未到点：不复活
        pm.tick(now + 199, 199);
        assertTrue(npcOwner.isDead());

        // 到点：复活
        pm.tick(now + 200, 1);
        assertFalse(npcOwner.isDead());
        assertEquals(600, npcOwner.getCurrentHealth()); // 100 + 50%*1000
        assertEquals(100, npcOwner.getCurrentMana());   // 0 + 50%*200
    }

    @Test
    @DisplayName("Relive：英雄 SHALL NOT 被被动回生复活（复活走 AskRebornHero）")
    void reliveShouldNotReviveHero() {
        int passiveId = 9004;

        PassiveEffectConfig pe = new PassiveEffectConfig();
        pe.setEffectId(1);
        pe.setType(PassiveEffectType.RELIVE);
        new PassiveEffectConfigService().setWaitMillis(pe, 200);
        new PassiveEffectConfigService().setHpBase(pe, 100);
        new PassiveEffectConfigService().setHpPercentPermille(pe, 500);
        new PassiveEffectConfigService().setMpBase(pe, 0);
        new PassiveEffectConfigService().setMpPercentPermille(pe, 500);

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.DIE);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        cfg.setEffectWhenDead(true);
        new PassiveSkillConfigService().addPassiveEffect(cfg, pe);
        cfgMgr.register(cfg);

        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);
        QuerySupport.unitQuery().getCombatAccess(owner).takeFinalDamage(owner, 2000, target);
        assertTrue(owner.isDead());

        pm.trigger(owner, PassiveSkillTriggerType.DIE, target, 0, 0, 0, now);
        pm.tick(now + 200, 1);

        assertTrue(owner.isDead(), "英雄 SHALL NOT 被被动回生原地复活（C++ 只对 NPC 进回生态）");
    }

    @Test
    @DisplayName("被动类Buff：挂载后可触发，移除后失效")
    void passiveBuffShouldMountAndUnmountPassiveSkill() {
        int passiveId = 9011;

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.MOVE);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        new PassiveSkillConfigService().setTargetType(cfg, PassiveSkillTargetType.SELF);
        new PassiveSkillConfigService().setTriggerNextEffectIds(cfg, java.util.List.of(99001));
        cfgMgr.register(cfg);

        session.getCapabilityBundle().registerUnit(owner);

        EffectConfig buffCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        buffCfg.setEffectId(70011);
        buffCfg.setEffectName("passive-buff");
        buffCfg.setEffectType(EffectType.BUFF);
        buffCfg.setDuration(5000);
        buffCfg.setEffectCateCode(26);
        buffCfg.setBaseValue(passiveId);

        long now = 1000;
        assertTrue(QuerySupport.unitQuery().getBuffManager(owner).addBuff(buffCfg, owner, now));

        rec.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 1);
        assertEquals(1, rec.triggeredEffectIds.size());
        assertEquals(99001, rec.triggeredEffectIds.get(0));

        BuffInstance inst = QuerySupport.unitQuery().getBuffManager(owner).getAllBuffs().iterator().next();
        assertTrue(QuerySupport.unitQuery().getBuffManager(owner).removeBuff(inst.getBuffId(), now + 2));
        pm.tick(now + 3, 1);

        rec.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 4);
        assertEquals(0, rec.triggeredEffectIds.size());
    }

    @Test
    @DisplayName("被动类Buff Reset叠层：不应重复挂载多个被动实例")
    void passiveBuffResetShouldNotDuplicatePassiveInstance() {
        int passiveId = 9012;

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.USE_SKILL);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        cfgMgr.register(cfg);

        session.getCapabilityBundle().registerUnit(owner);

        EffectConfig buffCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        buffCfg.setEffectId(70012);
        buffCfg.setEffectName("passive-buff-reset");
        buffCfg.setEffectType(EffectType.BUFF);
        buffCfg.setDuration(5000);
        buffCfg.setEffectCateCode(26);
        buffCfg.setBaseValue(passiveId);
        buffCfg.setReplaceType(ReplaceType.RESET);
        buffCfg.setReplaceTimes(3);
        buffCfg.setStackable(true);
        buffCfg.setMaxStacks(3);

        long t0 = 1000;
        long t1 = 1200;
        assertTrue(QuerySupport.unitQuery().getBuffManager(owner).addBuff(buffCfg, owner, t0));
        assertTrue(QuerySupport.unitQuery().getBuffManager(owner).addBuff(buffCfg, owner, t1));

        assertEquals(1, QuerySupport.unitQuery().getBuffManager(owner).getTotalBuffCount());
        assertEquals(1, pm.snapshotInstances().size());
    }

    @Test
    @DisplayName("触发目标过滤：AffectHero=false 时对英雄目标不触发")
    void affectHeroFalseShouldBlockHeroTargetTrigger() {
        int passiveId = 9021;

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.MOVE);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        new PassiveSkillConfigService().setTargetType(cfg, PassiveSkillTargetType.TRIGGER);
        cfg.setAffectHero(false);
        new PassiveSkillConfigService().setTriggerNextEffectIds(cfg, java.util.List.of(99121));
        cfgMgr.register(cfg);

        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        rec.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, target, 0, 0, 0, now + 1);
        assertEquals(0, rec.triggeredEffectIds.size());
    }

    @Test
    @DisplayName("资源消耗口径：仅Hero校验，且HP等于消耗值时允许触发")
    void resourceCostShouldApplyOnlyToHeroAndAllowEqualHpCost() {
        long now = 1000;

        // 非 Hero：即使配置了高额资源消耗，也不应拦截触发（对齐 C++）
        TestGameUnit soldier =
            new TestGameUnit(3001L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_1, 100, 10, 50, 20, 80, session);
        QuerySupport.unitQuery().getCombatAccess(soldier).initialize(soldier);

        int soldierPassiveId = 9022;
        PassiveSkillConfig soldierCfg = new PassiveSkillConfig();
        soldierCfg.setPassiveSkillId(soldierPassiveId);
        new PassiveSkillConfigService().addTriggerType(soldierCfg, PassiveSkillTriggerType.MOVE);
        new PassiveSkillConfigService().setTriggerRatePermille(soldierCfg, 1000);
        new PassiveSkillConfigService().setConsumeHp(soldierCfg, 9999);
        new PassiveSkillConfigService().setConsumeMp(soldierCfg, 9999);
        new PassiveSkillConfigService().setTargetType(soldierCfg, PassiveSkillTargetType.SELF);
        new PassiveSkillConfigService().setTriggerNextEffectIds(soldierCfg, java.util.List.of(99122));
        cfgMgr.register(soldierCfg);

        pm.addPassiveSkill(soldier, soldierPassiveId, now);
        rec.triggeredEffectIds.clear();
        pm.trigger(soldier, PassiveSkillTriggerType.MOVE, soldier, 0, 0, 0, now + 1);
        assertTrue(rec.triggeredEffectIds.contains(99122));

        // Hero：HP==ConsumeHP 时允许触发（C++ 用 '<' 判定资源不足）
        int heroPassiveId = 9023;
        PassiveSkillConfig heroCfg = new PassiveSkillConfig();
        heroCfg.setPassiveSkillId(heroPassiveId);
        new PassiveSkillConfigService().addTriggerType(heroCfg, PassiveSkillTriggerType.MOVE);
        new PassiveSkillConfigService().setTriggerRatePermille(heroCfg, 1000);
        new PassiveSkillConfigService().setConsumeHp(heroCfg, 100);
        new PassiveSkillConfigService().setConsumeMp(heroCfg, 50);
        new PassiveSkillConfigService().setTargetType(heroCfg, PassiveSkillTargetType.SELF);
        new PassiveSkillConfigService().setTriggerNextEffectIds(heroCfg, java.util.List.of(99123));
        cfgMgr.register(heroCfg);

        owner.setCurrentHealth(100);
        owner.setCurrentMana(50);
        pm.addPassiveSkill(owner, heroPassiveId, now);
        rec.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 2);

        assertTrue(rec.triggeredEffectIds.contains(99123));
        assertEquals(0, owner.getCurrentMana());
    }

    @Test
    @DisplayName("被动ConsumeCP与NotifyPassitiveSkillRelease：触发后扣CP并同步表现")
    void passiveConsumeCpAndReleaseNotifyShouldSync() {
        int passiveId = 9024;

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.MOVE);
        new PassiveSkillConfigService().setTriggerRatePermille(cfg, 1000);
        new PassiveSkillConfigService().setCooldownMs(cfg, 500);
        new PassiveSkillConfigService().setConsumeCp(cfg, 30);
        cfg.setHasReleaseEffect(true);
        new PassiveSkillConfigService().setTargetType(cfg, PassiveSkillTargetType.SELF);
        new PassiveSkillConfigService().setTriggerNextEffectIds(cfg, java.util.List.of(99124));
        cfgMgr.register(cfg);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(owner, 100);
        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        rec.triggeredEffectIds.clear();
        rec.releasedPassiveSkillIds.clear();
        rec.releasedPassiveTimeLeft.clear();
        rec.cpSnapshots.clear();

        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 1);

        assertTrue(rec.triggeredEffectIds.contains(99124));
        assertEquals(70, owner.getPersonalCp());
        assertEquals(1, rec.releasedPassiveSkillIds.size());
        assertEquals(passiveId, rec.releasedPassiveSkillIds.get(0));
        assertEquals(500, rec.releasedPassiveTimeLeft.get(0));
        assertEquals(1, rec.cpSnapshots.size());
        assertEquals(70, rec.cpSnapshots.get(0));

        // 冷却内再次触发：不应重复触发、不应继续扣CP
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 2);
        assertEquals(70, owner.getPersonalCp());
        assertEquals(1, rec.releasedPassiveSkillIds.size());
    }
}
