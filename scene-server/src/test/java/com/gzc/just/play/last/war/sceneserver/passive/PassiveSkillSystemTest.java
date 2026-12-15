package com.gzc.just.play.last.war.sceneserver.passive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.ReplaceType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;

@DisplayName("被动技能系统测试")
class PassiveSkillSystemTest {

    /** 测试用 NPC：被动回生只对 NPC 生效，需要一个真正的 NPC 子类实例。 */
    static final class TestNpc extends com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC {

        TestNpc(long objectId, BattleSession session) {
            super(objectId, 21001, "test-npc", GameObjectCamp.CAMP_1, 1000, 200, 100, 50, 100,
                TestBundles.from(new TestCapabilitySource(session)));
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
                TestBundles.from(new TestCapabilitySource(session)));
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

    static class RecordingSession extends BattleSession {
        private final java.util.List<Integer> triggeredEffectIds = new java.util.ArrayList<>();

        private final java.util.List<Integer> releasedPassiveSkillIds = new java.util.ArrayList<>();

        private final java.util.List<Integer> releasedPassiveTimeLeft = new java.util.ArrayList<>();

        private final java.util.List<Integer> cpSnapshots = new java.util.ArrayList<>();

        private final BattleCapabilityBundle bundle;

        public RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
            // 效果链句柄已改为后置 bind，录制入口 SHALL 经 spy 注入实际承载者。
            BattleEffectChainFacade facadeSpy = spy(getEffectChainFacade());
            doAnswer(invocation -> {
                triggeredEffectIds.addAll(invocation.getArgument(0));
                return null;
            }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            ((BattleEffectChainAccessImpl) super.getCapabilityBundle().getEffectChain())
                .bindEffectChainFacade(facadeSpy);
            BattleSession assembled = BattleSessions.create(battleId, battleName);
            try {
                for (java.lang.reflect.Field field : BattleSession.class.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())
                        || java.lang.reflect.Modifier.isFinal(field.getModifiers())) {
                        continue;
                    }
                    field.setAccessible(true);
                    field.set(this, field.get(assembled));
                }
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("failed to copy assembled fields", e);
            }
            BattleCapabilityBundle backend = BattleSessions.create(1L, "recording-backend")
                .getCapabilityBundle();
            bundle = TestBundles.from(new TestCapabilitySource(this, backend, true, true));
        }

        @Override
        public BattleCapabilityBundle getCapabilityBundle() {
            return bundle;
        }

        @Override
        public void addEffectsFromCfg(java.util.List<Integer> effectIds, GameUnit caster,
            java.util.List<GameUnit> targets, long nowMillis) {
            if (effectIds != null) {
                triggeredEffectIds.addAll(effectIds);
            }
        }

        @Override
        public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
            releasedPassiveSkillIds.add(passiveSkillId);
            releasedPassiveTimeLeft.add(timeLeftMillis);
        }

        @Override
        public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
            cpSnapshots.add(personCp);
        }
    }

    private RecordingSession session;

    private PassiveSkillManager pm;

    private PassiveSkillConfigManager cfgMgr;

    private TestGameUnit owner;

    private TestGameUnit target;

    @BeforeEach
    void setUp() {
        session = new RecordingSession(1L, "test");
        TestCapabilitySource source = new TestCapabilitySource(session);
        pm = new PassiveSkillManager(TestBundles.from(source), TestBundles.from(source),
            TestBundles.from(source), TestBundles.from(source));
        com.gzc.just.play.last.war.common.compat.ReflectionTestUtils.setField(session, "passiveSkillManager", pm);
        cfgMgr = session.getCapabilityBundle().getPassiveSkillConfig();
        cfgMgr.clearAll();

        owner = new TestGameUnit(1001L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 100, 50, 100, session);
        target = new TestGameUnit(2001L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 800, 150, 80, 40, 80, session);
        new GameUnitQueryService().getCombatAccess(owner).initialize(owner);
        new GameUnitQueryService().getCombatAccess(target).initialize(target);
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

        new GameUnitQueryService().getCombatAccess(owner).takeFinalDamage(owner, 500, target);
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
        new GameUnitQueryService().getCombatAccess(npcOwner).initialize(npcOwner);

        pm.addPassiveSkill(npcOwner, passiveId, now);

        // 击杀 npcOwner
        new GameUnitQueryService().getCombatAccess(npcOwner).takeFinalDamage(npcOwner, 2000, target);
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
        new GameUnitQueryService().getCombatAccess(owner).takeFinalDamage(owner, 2000, target);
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

        EffectConfig buffCfg = new EffectConfig();
        buffCfg.setEffectId(70011);
        buffCfg.setEffectName("passive-buff");
        buffCfg.setEffectType(EffectType.BUFF);
        buffCfg.setDuration(5000);
        buffCfg.setEffectCateCode(26);
        buffCfg.setBaseValue(passiveId);

        long now = 1000;
        assertTrue(new GameUnitQueryService().getBuffManager(owner).addBuff(buffCfg, owner, now));

        session.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 1);
        assertEquals(1, session.triggeredEffectIds.size());
        assertEquals(99001, session.triggeredEffectIds.get(0));

        BuffInstance inst = new GameUnitQueryService().getBuffManager(owner).getAllBuffs().iterator().next();
        assertTrue(new GameUnitQueryService().getBuffManager(owner).removeBuff(inst.getBuffId(), now + 2));
        pm.tick(now + 3, 1);

        session.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 4);
        assertEquals(0, session.triggeredEffectIds.size());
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

        EffectConfig buffCfg = new EffectConfig();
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
        assertTrue(new GameUnitQueryService().getBuffManager(owner).addBuff(buffCfg, owner, t0));
        assertTrue(new GameUnitQueryService().getBuffManager(owner).addBuff(buffCfg, owner, t1));

        assertEquals(1, new GameUnitQueryService().getBuffManager(owner).getTotalBuffCount());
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

        session.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, target, 0, 0, 0, now + 1);
        assertEquals(0, session.triggeredEffectIds.size());
    }

    @Test
    @DisplayName("资源消耗口径：仅Hero校验，且HP等于消耗值时允许触发")
    void resourceCostShouldApplyOnlyToHeroAndAllowEqualHpCost() {
        long now = 1000;

        // 非 Hero：即使配置了高额资源消耗，也不应拦截触发（对齐 C++）
        TestGameUnit soldier =
            new TestGameUnit(3001L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_1, 100, 10, 50, 20, 80, session);
        new GameUnitQueryService().getCombatAccess(soldier).initialize(soldier);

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
        session.triggeredEffectIds.clear();
        pm.trigger(soldier, PassiveSkillTriggerType.MOVE, soldier, 0, 0, 0, now + 1);
        assertTrue(session.triggeredEffectIds.contains(99122));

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
        session.triggeredEffectIds.clear();
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 2);

        assertTrue(session.triggeredEffectIds.contains(99123));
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

        new GameUnitWriteDao().setPersonalCp(owner, 100);
        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        session.triggeredEffectIds.clear();
        session.releasedPassiveSkillIds.clear();
        session.releasedPassiveTimeLeft.clear();
        session.cpSnapshots.clear();

        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 1);

        assertTrue(session.triggeredEffectIds.contains(99124));
        assertEquals(70, owner.getPersonalCp());
        assertEquals(1, session.releasedPassiveSkillIds.size());
        assertEquals(passiveId, session.releasedPassiveSkillIds.get(0));
        assertEquals(500, session.releasedPassiveTimeLeft.get(0));
        assertEquals(1, session.cpSnapshots.size());
        assertEquals(70, session.cpSnapshots.get(0));

        // 冷却内再次触发：不应重复触发、不应继续扣CP
        pm.trigger(owner, PassiveSkillTriggerType.MOVE, owner, 0, 0, 0, now + 2);
        assertEquals(70, owner.getPersonalCp());
        assertEquals(1, session.releasedPassiveSkillIds.size());
    }
}
