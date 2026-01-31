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
        // def=100 => defFactor=2 => 100/2=50
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(100);

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.isDodged()).isFalse();
        assertThat(r.isCritical()).isFalse();
        assertThat(r.getBaseDamage()).isEqualTo(100);
        assertThat(r.getFinalDamage()).isEqualTo(50);
    }

    @Test
    void physicalDefense_negative_defMatchesCxxCurve() {
        // def=-50 => defFactor=(100-(-50))/(100-2(-50))=150/200=0.75
        // 100/0.75=133.333 => (int)133
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(-50);

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.getBaseDamage()).isEqualTo(100);
        assertThat(r.getFinalDamage()).isEqualTo(133);
    }

    @Test
    void reduceNumAndPercent_truncationMatchesCxx() {
        // afterDefense=100
        // (int)(100-10)=90
        // (int)(90*0.8)=72
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);
        def.setPhysicalDamageReduceNum(10);
        def.setPhysicalDamageReduceRate(200); // 千分比：20%

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.getBaseDamage()).isEqualTo(100);
        assertThat(r.getFinalDamage()).isEqualTo(72);
    }

    @Test
    void normalAttackCrit_usesUnitCritRate_andBase2xMultiplier() {
        // 让普攻必暴：unitCritRate=10000 => /10 = 1000permille
        // multiplier = 2.0（effect 无额外暴伤，unitCritDamage=0）
        // raw=100 => afterCrit=200 => final=200
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);

        atk.setCritRate(10000);
        atk.setCritDamage(0);

        EffectConfig cfg = basePhysicalEffect(100);
        cfg.setCanCrit(true);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, true);
        assertThat(r.isCritical()).isTrue();
        assertThat(r.getBaseDamage()).isEqualTo(200);
        assertThat(r.getFinalDamage()).isEqualTo(200);
    }


    @Test
    void skillCrit_usesEffectConfigBlastFieldsOnly() {
        // 非普攻：只用 effectConfig 的暴击配置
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
        assertThat(r.getBaseDamage()).isEqualTo(200);
        assertThat(r.getFinalDamage()).isEqualTo(200);
    }

    @Test
    void skillCrit_doesNotFallbackToUnitCritWhenBlastRateMissing() {
        // 非普攻：即使单位自身暴击率=100%，没有 effectConfig.blastRatePermille 也不应暴击。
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
        assertThat(r.getBaseDamage()).isEqualTo(100);
        assertThat(r.getFinalDamage()).isEqualTo(100);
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


}

