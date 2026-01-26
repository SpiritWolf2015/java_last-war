package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 对齐 C++ `SSSkillEffect_Caculate::CaculateSkillEffectOnce` + `CSSGameUnit::ApplyHurt` 的关键口径回归。
 *
 * <p>说明：这里刻意覆盖 C++ 的“隐式 int 截断”行为（不是四舍五入），以避免后续改动导致数值漂移。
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
        // C++：raw = base + 1（正数补1）；hurtValue = (int)raw
        // def=100 => defFactor=2 => hurt/defFactor=50.5 => (int)50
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
        // def=-50 => defFactor=(100-(-50))/(100-2(-50))=150/200=0.75
        // raw=101 => 101/0.75=134.666 => (int)134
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
        // raw=101
        // afterDefense=101
        // (int)(101-10)=91
        // (int)(91*0.8)=72
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);
        def.setPhysicalDamageReduceNum(10);
        def.setPhysicalDamageReduceRate(200); // C++ 千分比：20%

        EffectConfig cfg = basePhysicalEffect(100);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertThat(r.getBaseDamage()).isEqualTo(101);
        assertThat(r.getFinalDamage()).isEqualTo(72);
    }

    @Test
    void normalAttackCrit_usesUnitCritRate_andBase2xMultiplier() {
        // 让普攻必暴：unitCritRate=10000 => /10 = 1000permille
        // multiplier = 2.0（effect 无额外暴伤，unitCritDamage=0）
        // raw=101 => afterCrit=202 => final=202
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
}
