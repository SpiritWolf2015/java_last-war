package com.gzc.just.play.last.war.sceneserver.damage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

/**
 * 对齐 C++ `SSSkillEffect_Caculate::CaculateSkillEffectOnce` + `CSSGameUnit::ApplyHurt` 的关键口径回归。
 *
 * <p>说明：取整口径以 C++ float->int 的“向 0 截断”为准，并在 Java 侧收口到同一个入口方法。
 */
public class CxxDamageConsistencyTest {

    private static class TestUnit extends GameUnit {

        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0);
        }

        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp, BattleSession session) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0, session.getCapabilityBundle());
        }

    }

    private static EffectConfig basePhysicalEffect(int baseValue) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(EffectDamageType.PHYSICAL);
        cfg.setBaseValue(baseValue);
        cfg.setCanDodge(false);
        cfg.setCanCrit(false);
        return cfg;
    }

    @Test
    void physicalDefense_positive_def_truncationMatchesCxx() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        // 对齐 C++：正数 value++
        // base=100 => raw=101
        // def=100 => defFactor=2 => 101/2=50.5 => (int)50
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        def.setPhysicalDefense(100);

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                            new ProcessGameUnitQueryDao(),
                                    new GameUnitQueryService(new SkillStateService(),
                                        new GameObjectService(new ProcessGameObjectQueryDao(),
                                            new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                BattleValueFactoryServices.DAO),
                                new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                    new CampRelationService(
                                        new ProcessGameObjectCampQueryDao()),
                                            new BattleMathService(BattleValueFactoryServices.DAO),
                                            new BattleUnitImpactService(),
                                                BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                        def,
                    cfg,
                false);
        assertThat(r.isDodged()).isFalse();
        assertThat(r.isCritical()).isFalse();
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(50);
    }

    @Test
    void physicalDefense_negative_defMatchesCxxCurve() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        // 对齐 C++：正数 value++
        // base=100 => raw=101
        // def=-50 => defFactor=(100-(-50))/(100-2(-50))=150/200=0.75
        // 101/0.75=134.666 => (int)134
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        def.setPhysicalDefense(-50);

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                            new ProcessGameUnitQueryDao(),
                                    new GameUnitQueryService(new SkillStateService(),
                                        new GameObjectService(new ProcessGameObjectQueryDao(),
                                            new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                BattleValueFactoryServices.DAO),
                                new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                    new CampRelationService(
                                        new ProcessGameObjectCampQueryDao()),
                                            new BattleMathService(BattleValueFactoryServices.DAO),
                                            new BattleUnitImpactService(),
                                                BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                        def,
                    cfg,
                false);
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(134);
    }

    @Test
    void reduceNumAndPercent_truncationMatchesCxx() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        // 对齐 C++：正数 value++
        // base=100 => raw=101
        // (int)(101-10)=91
        // (int)(91*0.8)=72
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        def.setPhysicalDefense(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPhysicalDamageReduceNum(def, 10);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPhysicalDamageReduceRate(def,
            200); // 千分比：20%

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                            new ProcessGameUnitQueryDao(),
                                    new GameUnitQueryService(new SkillStateService(),
                                        new GameObjectService(new ProcessGameObjectQueryDao(),
                                            new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                BattleValueFactoryServices.DAO),
                                new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                    new CampRelationService(
                                        new ProcessGameObjectCampQueryDao()),
                                            new BattleMathService(BattleValueFactoryServices.DAO),
                                            new BattleUnitImpactService(),
                                                BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                        def,
                    cfg,
                false);
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(72);
    }

    @Test
    void normalAttackCrit_usesUnitCritRate_andBase2xMultiplier() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        // 让普攻必暴：unitCritRate=10000 => /10 = 1000permille
        // multiplier = 2.0（effect 无额外暴伤，unitCritDamage=0）
        // 对齐 C++：正数 value++ => raw=101
        // afterCrit=202 => final=202
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        def.setPhysicalDefense(0);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritRate(atk, 10000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritDamage(atk, 0);

        EffectConfig cfg = basePhysicalEffect(100);
        cfg.setCanCrit(true);

        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                            new ProcessGameUnitQueryDao(),
                                    new GameUnitQueryService(new SkillStateService(),
                                        new GameObjectService(new ProcessGameObjectQueryDao(),
                                            new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                BattleValueFactoryServices.DAO),
                                new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                    new CampRelationService(
                                        new ProcessGameObjectCampQueryDao()),
                                            new BattleMathService(BattleValueFactoryServices.DAO),
                                            new BattleUnitImpactService(),
                                                BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                        def,
                    cfg,
                true);
        assertThat(r.isCritical()).isTrue();
        assertThat(r.getBaseDamage()).isEqualTo(202);
        assertThat(r.getFinalDamage()).isEqualTo(202);
    }

    @Test
    void skillCrit_usesEffectConfigBlastFieldsOnly() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        // 非普攻：只用 effectConfig 的暴击配置
        // 对齐 C++：正数 value++ => raw=101 => 暴击后 202
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        def.setPhysicalDefense(0);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritRate(atk, 0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritDamage(atk, 0);

        EffectConfig cfg = basePhysicalEffect(100);
        cfg.setCanCrit(true);
        cfg.setBlastRatePermille(1000);
        cfg.setBlastDamageRatePermille(0);

        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                            new ProcessGameUnitQueryDao(),
                                    new GameUnitQueryService(new SkillStateService(),
                                        new GameObjectService(new ProcessGameObjectQueryDao(),
                                            new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                BattleValueFactoryServices.DAO),
                                new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                    new CampRelationService(
                                        new ProcessGameObjectCampQueryDao()),
                                            new BattleMathService(BattleValueFactoryServices.DAO),
                                            new BattleUnitImpactService(),
                                                BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                        def,
                    cfg,
                false);
        assertThat(r.isCritical()).isTrue();
        assertThat(r.getBaseDamage()).isEqualTo(202);
        assertThat(r.getFinalDamage()).isEqualTo(202);
    }

    @Test
    void skillCrit_doesNotFallbackToUnitCritWhenBlastRateMissing() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        // 非普攻：即使单位自身暴击率=100%，没有 effectConfig.blastRatePermille 也不应暴击。
        // 对齐 C++：正数 value++ => base=100 => 101
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        def.setPhysicalDefense(0);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritRate(atk, 10000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritDamage(atk, 0);

        EffectConfig cfg = basePhysicalEffect(100);
        cfg.setCanCrit(true);
        cfg.setBlastRatePermille(0);
        cfg.setBlastDamageRatePermille(0);

        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                            new ProcessGameUnitQueryDao(),
                                    new GameUnitQueryService(new SkillStateService(),
                                        new GameObjectService(new ProcessGameObjectQueryDao(),
                                            new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                BattleValueFactoryServices.DAO),
                                new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                    new CampRelationService(
                                        new ProcessGameObjectCampQueryDao()),
                                            new BattleMathService(BattleValueFactoryServices.DAO),
                                            new BattleUnitImpactService(),
                                                BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                        def,
                    cfg,
                false);
        assertThat(r.isCritical()).isFalse();
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(101);
    }

    @Test
    void lifeSteal_permille_truncationMatchesCxx() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        // 对齐 C++：heal = (int)(hurtValue * suckBloodPermille / 1000)
        // 例如：hurtValue=11, suckBlood=150(15%) => 11*0.15=1.65 => (int)1
        int healed = new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO))
            .calculateLifeSteal(11, 150);
        assertThat(healed).isEqualTo(1);

        TestUnit u = new TestUnit(101, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        u.setMaxHealth(1000);
        u.setCurrentHealth(900);
        QuerySupport.unitQuery().getCombatAccess(u).restoreHealth(u, healed, GSToGC.HPMPChangeReason.SkillConsume);
        assertThat(u.getCurrentHealth()).isEqualTo(901);
        assertThat(u.getLastHpChangeReason()).isEqualTo(GSToGC.HPMPChangeReason.SkillConsume);
    }

    @Test
    void checkObjCanBeHurt_blocksDamageAsMiss() {
        BattleSession session = BattleSessions.create(9998L, "test-check");

        TestUnit atk = new TestUnit(910001, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(910002, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);

        session.getCapabilityBundle().registerUnit(atk);
        session.getCapabilityBundle().registerUnit(def);
        session.setObjCanBeHurtChecker((beHurt, attacker) -> false);

        try {
            EffectConfig cfg = basePhysicalEffect(100);
            DamageResult r = new DamageService(
                new ProcessDamageResultQueryDao(),
                                new ProcessGameUnitQueryDao(),
                                        new GameUnitQueryService(new SkillStateService(),
                                            new GameObjectService(new ProcessGameObjectQueryDao(),
                                                new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                                    BattleValueFactoryServices.DAO),
                                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                        new CampRelationService(
                                            new ProcessGameObjectCampQueryDao()),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                new BattleUnitImpactService(),
                                                    BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                            def,
                        cfg,
                    false);

            // 对齐 C++：InvalidTarget 视为“未命中/不生效”，这里用 dodged 表示不结算后续命中链。
            assertThat(r.isDodged()).isTrue();
            assertThat(r.getFinalDamage()).isEqualTo(0);
            assertThat(r.getDamageReason()).contains("无效目标");
        } finally {
            session.getCapabilityBundle().unregisterUnit(atk.getObjectId(), "test-cleanup");
            session.getCapabilityBundle().unregisterUnit(def.getObjectId(), "test-cleanup");
        }
    }

    @Test
    void battleRng_seedReset_makesDodgeAndCritDeterministic() {

        BattleSession session = BattleSessions.create(9999L, "test");

        // 避免污染其他测试：使用独立 objGuid，并在 finally 清理 unit->session 绑定
        TestUnit atk = new TestUnit(900001, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(900002, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);

        session.getCapabilityBundle().registerUnit(atk);
        session.getCapabilityBundle().registerUnit(def);

        try {
            def.setPhysicalDefense(0);
            def.setDodgeRate(5000); // 50%

            EffectConfig cfg = basePhysicalEffect(100);
            cfg.setCanDodge(true);
            cfg.setCanCrit(true);
            cfg.setBlastRatePermille(500);       // 50%
            cfg.setBlastDamageRatePermille(0);   // 基准 2.0 倍

            session.setRandomSeed(42L);
            DamageResult r1 = new DamageService(
                new ProcessDamageResultQueryDao(),
                                new ProcessGameUnitQueryDao(),
                                        new GameUnitQueryService(new SkillStateService(),
                                            new GameObjectService(new ProcessGameObjectQueryDao(),
                                                new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                                    BattleValueFactoryServices.DAO),
                                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                        new CampRelationService(
                                            new ProcessGameObjectCampQueryDao()),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                new BattleUnitImpactService(),
                                                    BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                            def,
                        cfg,
                    false);

            session.setRandomSeed(42L);
            DamageResult r2 = new DamageService(
                new ProcessDamageResultQueryDao(),
                                new ProcessGameUnitQueryDao(),
                                        new GameUnitQueryService(new SkillStateService(),
                                            new GameObjectService(new ProcessGameObjectQueryDao(),
                                                new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                                    BattleValueFactoryServices.DAO),
                                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                        new CampRelationService(
                                            new ProcessGameObjectCampQueryDao()),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                new BattleUnitImpactService(),
                                                    BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                            def,
                        cfg,
                    false);

            assertThat(r2.isDodged()).isEqualTo(r1.isDodged());
            assertThat(r2.isCritical()).isEqualTo(r1.isCritical());
            assertThat(r2.getFinalDamage()).isEqualTo(r1.getFinalDamage());
        } finally {
            session.getCapabilityBundle().unregisterUnit(atk.getObjectId(), "test-cleanup");
            session.getCapabilityBundle().unregisterUnit(def.getObjectId(), "test-cleanup");
        }
    }

    @Test
    void hpChangeReason_normalAttackCritical_isBloastHurt() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);

        int actual = QuerySupport.unitQuery().getCombatAccess(def).takeFinalDamageWithPassive(def, 10, atk, true,
            true, 10,
            System.currentTimeMillis());
        assertThat(actual).isEqualTo(10);
        assertThat(def.getLastHpChangeReason()).isEqualTo(GSToGC.HPMPChangeReason.BloastHurt);
    }

    @Test
    void notifyBlastHurt_broadcastsToBattleWhenCriticalDamageApplied() {
        BattleSession session = BattleSessions.create(9997L, "test-blast");

        java.util.concurrent.atomic.AtomicReference<GSToGC.NotifyBlastHurt> ref =
            new java.util.concurrent.atomic.AtomicReference<>();
        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt_VALUE) {
                ref.set((GSToGC.NotifyBlastHurt) msg);
            }
        });

        TestUnit atk = new TestUnit(920001, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit def = new TestUnit(920002, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        session.getCapabilityBundle().registerUnit(atk);
        session.getCapabilityBundle().registerUnit(def);

        try {
            int actual = QuerySupport.unitQuery().getCombatAccess(def).takeFinalDamageWithPassive(def, 10, atk, true,
                true, 10,
                System.currentTimeMillis());
            assertThat(actual).isEqualTo(10);

            GSToGC.NotifyBlastHurt msg = ref.get();
            assertThat(msg).isNotNull();
            assertThat(msg.getGuid()).isEqualTo(def.getObjectId());
            assertThat(msg.getBlasthp()).isEqualTo(10);
        } finally {
            session.getCapabilityBundle().unregisterUnit(atk.getObjectId(), "test-cleanup");
            session.getCapabilityBundle().unregisterUnit(def.getObjectId(), "test-cleanup");
        }
    }

    @Test
    void effectMgr_dependentEffects_latestOwnerWins_matchesCxxOrdering() throws Exception {
        // 对齐 C++ AddEffectsFromCfg：依赖关系只按“最近一个被依赖者”生效。
        // cfg：A（依赖 X），B（依赖 X），X
        // => X 只应挂到 B 上。
        BattleSession session = BattleSessions.create(9996L, "test-depend-order");
        com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager cfgMgr = session.getCapabilityBundle()
            .getSkillConfig();

        EffectConfig a = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        a.setEffectId(71001);
        a.setEffectType(EffectType.HEAL);
        a.setEffectName("dep-owner-A");
        a.setBaseValue(0);
        a.setTriggerChance(1.0f);

        EffectConfig b = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        b.setEffectId(71002);
        b.setEffectType(EffectType.HEAL);
        b.setEffectName("dep-owner-B");
        b.setBaseValue(0);
        b.setTriggerChance(1.0f);

        EffectConfig x = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        x.setEffectId(71003);
        x.setEffectType(EffectType.HEAL);
        x.setEffectName("dep-X");
        x.setBaseValue(0);
        x.setTriggerChance(1.0f);

        cfgMgr.registerEffectConfig(a);
        cfgMgr.registerEffectConfig(b);
        cfgMgr.registerEffectConfig(x);

        TestUnit caster = new TestUnit(930001, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit target = new TestUnit(930002, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        try {
            java.util.List<NextEffectCfg> list = java.util.Arrays.asList(
                new NextEffectCfg(71001, 0, java.util.Arrays.asList(71003)),
                new NextEffectCfg(71002, 0, java.util.Arrays.asList(71003)),
                new NextEffectCfg(71003, 0, java.util.Collections.emptyList()));

            session.addEffectsFromNextCfgs(list, caster, java.util.Collections.singletonList(target),
                System.currentTimeMillis(), null, null);

            com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager em = session.getEffectManager();
            java.lang.reflect.Field f = em.getClass().getDeclaredField("activeEffects");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect> active =
                (java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect>) f.get(em);

            com.gzc.just.play.last.war.sceneserver.skill.SkillEffect effA = null;
            com.gzc.just.play.last.war.sceneserver.skill.SkillEffect effB = null;
            for (com.gzc.just.play.last.war.sceneserver.skill.SkillEffect e : active) {
                if (e == null || e.getConfig() == null) {
                    continue;
                }
                int id = e.getConfig().getEffectId();
                if (id == 71001) {
                    effA = e;
                } else if (id == 71002) {
                    effB = e;
                }
            }

            assertThat(effA).isNotNull();
            assertThat(effB).isNotNull();

            java.lang.reflect.Field depF =
                com.gzc.just.play.last.war.sceneserver.skill.SkillEffect.class.getDeclaredField("dependentEffects");
            depF.setAccessible(true);

            @SuppressWarnings("unchecked")
            java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect> depsA =
                (java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect>) depF.get(effA);
            @SuppressWarnings("unchecked")
            java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect> depsB =
                (java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect>) depF.get(effB);

            assertThat(depsA).isEmpty();
            assertThat(depsB).hasSize(1);
            assertThat(depsB.get(0).getConfig().getEffectId()).isEqualTo(71003);
        } finally {
            session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-cleanup");
            session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "test-cleanup");
        }
    }

    @Test
    void effectMgr_dependentEffects_orderMatters_dependentBeforeOwnerNotLinked() throws Exception {
        // 对齐 C++：依赖关系只会挂接“出现在被依赖者之后”的效果。
        BattleSession session = BattleSessions.create(9995L, "test-depend-order2");
        com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager cfgMgr = session.getCapabilityBundle()
            .getSkillConfig();

        EffectConfig owner = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        owner.setEffectId(71011);
        owner.setEffectType(EffectType.HEAL);
        owner.setEffectName("dep-owner");
        owner.setBaseValue(0);
        owner.setTriggerChance(1.0f);

        EffectConfig dep = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        dep.setEffectId(71012);
        dep.setEffectType(EffectType.HEAL);
        dep.setEffectName("dep");
        dep.setBaseValue(0);
        dep.setTriggerChance(1.0f);

        cfgMgr.registerEffectConfig(owner);
        cfgMgr.registerEffectConfig(dep);

        TestUnit caster = new TestUnit(940001, GameObjectType.HERO, GameObjectCamp.CAMP_1, session);
        TestUnit target = new TestUnit(940002, GameObjectType.HERO, GameObjectCamp.CAMP_2, session);
        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        try {
            java.util.List<NextEffectCfg> list = java.util.Arrays.asList(
                new NextEffectCfg(71012, 0, java.util.Collections.emptyList()),
                new NextEffectCfg(71011, 0, java.util.Arrays.asList(71012)));

            session.addEffectsFromNextCfgs(list, caster, java.util.Collections.singletonList(target),
                System.currentTimeMillis(), null, null);

            com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager em = session.getEffectManager();
            java.lang.reflect.Field f = em.getClass().getDeclaredField("activeEffects");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect> active =
                (java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect>) f.get(em);

            com.gzc.just.play.last.war.sceneserver.skill.SkillEffect effOwner = null;
            for (com.gzc.just.play.last.war.sceneserver.skill.SkillEffect e : active) {
                if (e == null || e.getConfig() == null) {
                    continue;
                }
                if (e.getConfig().getEffectId() == 71011) {
                    effOwner = e;
                    break;
                }
            }

            assertThat(effOwner).isNotNull();

            java.lang.reflect.Field depF =
                com.gzc.just.play.last.war.sceneserver.skill.SkillEffect.class.getDeclaredField("dependentEffects");
            depF.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect> deps =
                (java.util.List<com.gzc.just.play.last.war.sceneserver.skill.SkillEffect>) depF.get(effOwner);

            assertThat(deps).isEmpty();
        } finally {
            session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-cleanup");
            session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "test-cleanup");
        }
    }

}
