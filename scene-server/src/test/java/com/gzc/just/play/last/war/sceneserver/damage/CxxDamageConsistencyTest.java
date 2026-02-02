package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.Test;


import static org.assertj.core.api.Assertions.assertThat;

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

        @Override
        protected void checkDeadState() {
            // 测试用：不需要死亡状态机
        }
    }

    private static EffectConfig basePhysicalEffect(int baseValue) {
        EffectConfig cfg = new EffectConfig();
        cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
        cfg.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
        cfg.setBaseValue(baseValue);
        cfg.setCanDodge(false);
        cfg.setCanCrit(false);
        return cfg;
    }

    @Test
    void physicalDefense_positive_def_truncationMatchesCxx() {
        // 对齐 C++：正数 value++
        // base=100 => raw=101
        // def=100 => defFactor=2 => 101/2=50.5 => (int)50
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(100);

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.isDodged()).isFalse();
        assertThat(r.isCritical()).isFalse();
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(50);
    }


    @Test
    void physicalDefense_negative_defMatchesCxxCurve() {
        // 对齐 C++：正数 value++
        // base=100 => raw=101
        // def=-50 => defFactor=(100-(-50))/(100-2(-50))=150/200=0.75
        // 101/0.75=134.666 => (int)134
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(-50);

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(134);
    }


    @Test
    void reduceNumAndPercent_truncationMatchesCxx() {
        // 对齐 C++：正数 value++
        // base=100 => raw=101
        // (int)(101-10)=91
        // (int)(91*0.8)=72
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);
        def.setPhysicalDamageReduceNum(10);
        def.setPhysicalDamageReduceRate(200); // 千分比：20%

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(72);
    }


    @Test
    void normalAttackCrit_usesUnitCritRate_andBase2xMultiplier() {
        // 让普攻必暴：unitCritRate=10000 => /10 = 1000permille
        // multiplier = 2.0（effect 无额外暴伤，unitCritDamage=0）
        // 对齐 C++：正数 value++ => raw=101
        // afterCrit=202 => final=202
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);

        atk.setCritRate(10000);
        atk.setCritDamage(0);

        EffectConfig cfg = basePhysicalEffect(100);
        cfg.setCanCrit(true);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, true);
        assertThat(r.isCritical()).isTrue();
        assertThat(r.getBaseDamage()).isEqualTo(202);
        assertThat(r.getFinalDamage()).isEqualTo(202);
    }



    @Test
    void skillCrit_usesEffectConfigBlastFieldsOnly() {
        // 非普攻：只用 effectConfig 的暴击配置
        // 对齐 C++：正数 value++ => raw=101 => 暴击后 202
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);

        atk.setCritRate(0);
        atk.setCritDamage(0);

        EffectConfig cfg = basePhysicalEffect(100);
        cfg.setCanCrit(true);
        cfg.setBlastRatePermille(1000);
        cfg.setBlastDamageRatePermille(0);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.isCritical()).isTrue();
        assertThat(r.getBaseDamage()).isEqualTo(202);
        assertThat(r.getFinalDamage()).isEqualTo(202);
    }


    @Test
    void skillCrit_doesNotFallbackToUnitCritWhenBlastRateMissing() {
        // 非普攻：即使单位自身暴击率=100%，没有 effectConfig.blastRatePermille 也不应暴击。
        // 对齐 C++：正数 value++ => base=100 => 101
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);

        atk.setCritRate(10000);
        atk.setCritDamage(0);

        EffectConfig cfg = basePhysicalEffect(100);
        cfg.setCanCrit(true);
        cfg.setBlastRatePermille(0);
        cfg.setBlastDamageRatePermille(0);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.isCritical()).isFalse();
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(101);
    }

    @Test
    void lifeSteal_permille_truncationMatchesCxx() {
        // 对齐 C++：heal = (int)(hurtValue * suckBloodPermille / 1000)
        // 例如：hurtValue=11, suckBlood=150(15%) => 11*0.15=1.65 => (int)1
        int healed = com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator.calculateLifeSteal(11, 150);
        assertThat(healed).isEqualTo(1);

        TestUnit u = new TestUnit(101, GameObjectType.HERO, GameObjectCamp.RED);
        u.setMaxHealth(1000);
        u.setCurrentHealth(900);
        u.restoreHealth(healed, GSToGC.HPMPChangeReason.SkillConsume);
        assertThat(u.getCurrentHealth()).isEqualTo(901);
        assertThat(u.getLastHpChangeReason()).isEqualTo(GSToGC.HPMPChangeReason.SkillConsume);
    }

    @Test
    void checkObjCanBeHurt_blocksDamageAsMiss() {
        BattleSession session = new BattleSession(9998L, "test-check");

        TestUnit atk = new TestUnit(910001, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(910002, GameObjectType.HERO, GameObjectCamp.BLUE);

        session.registerUnit(atk);
        session.registerUnit(def);
        session.setObjCanBeHurtChecker((beHurt, attacker) -> false);

        try {
            EffectConfig cfg = basePhysicalEffect(100);
            DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);

            // 对齐 C++：InvalidTarget 视为“未命中/不生效”，这里用 dodged 表示不结算后续命中链。
            assertThat(r.isDodged()).isTrue();
            assertThat(r.getFinalDamage()).isEqualTo(0);
            assertThat(r.getDamageReason()).contains("无效目标");
        } finally {
            session.unregisterUnit(atk.getObjectId(), "test-cleanup");
            session.unregisterUnit(def.getObjectId(), "test-cleanup");
        }
    }


    @Test
    void battleRng_seedReset_makesDodgeAndCritDeterministic() {

        BattleSession session = new BattleSession(9999L, "test");

        // 避免污染其他测试：使用独立 objGuid，并在 finally 清理 unit->session 绑定
        TestUnit atk = new TestUnit(900001, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(900002, GameObjectType.HERO, GameObjectCamp.BLUE);

        session.registerUnit(atk);
        session.registerUnit(def);

        try {
            def.setPhysicalDefense(0);
            def.setDodgeRate(5000); // 50%

            EffectConfig cfg = basePhysicalEffect(100);
            cfg.setCanDodge(true);
            cfg.setCanCrit(true);
            cfg.setBlastRatePermille(500);       // 50%
            cfg.setBlastDamageRatePermille(0);   // 基准 2.0 倍

            session.setRandomSeed(42L);
            DamageResult r1 = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);

            session.setRandomSeed(42L);
            DamageResult r2 = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);

            assertThat(r2.isDodged()).isEqualTo(r1.isDodged());
            assertThat(r2.isCritical()).isEqualTo(r1.isCritical());
            assertThat(r2.getFinalDamage()).isEqualTo(r1.getFinalDamage());
        } finally {
            session.unregisterUnit(atk.getObjectId(), "test-cleanup");
            session.unregisterUnit(def.getObjectId(), "test-cleanup");
        }
    }

    @Test
    void hpChangeReason_normalAttackCritical_isBloastHurt() {
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);

        int actual = def.takeFinalDamageWithPassive(10, atk, true, true, 10, System.currentTimeMillis());
        assertThat(actual).isEqualTo(10);
        assertThat(def.getLastHpChangeReason()).isEqualTo(GSToGC.HPMPChangeReason.BloastHurt);
    }

    @Test
    void notifyBlastHurt_broadcastsToBattleWhenCriticalDamageApplied() {
        BattleSession session = new BattleSession(9997L, "test-blast");

        java.util.concurrent.atomic.AtomicReference<GSToGC.NotifyBlastHurt> ref = new java.util.concurrent.atomic.AtomicReference<>();
        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt_VALUE) {
                ref.set((GSToGC.NotifyBlastHurt) msg);
            }
        });

        TestUnit atk = new TestUnit(920001, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(920002, GameObjectType.HERO, GameObjectCamp.BLUE);
        session.registerUnit(atk);
        session.registerUnit(def);

        try {
            int actual = def.takeFinalDamageWithPassive(10, atk, true, true, 10, System.currentTimeMillis());
            assertThat(actual).isEqualTo(10);

            GSToGC.NotifyBlastHurt msg = ref.get();
            assertThat(msg).isNotNull();
            assertThat(msg.getGuid()).isEqualTo(def.getObjectId());
            assertThat(msg.getBlasthp()).isEqualTo(10);
        } finally {
            session.unregisterUnit(atk.getObjectId(), "test-cleanup");
            session.unregisterUnit(def.getObjectId(), "test-cleanup");
        }
    }


}


