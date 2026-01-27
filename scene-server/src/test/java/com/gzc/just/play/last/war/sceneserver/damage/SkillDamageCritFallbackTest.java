package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillDamageCritFallbackTest {

    private static class TestUnit extends GameUnit {
        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0);
        }

        @Override
        protected void checkDeadState() {
            // no-op
        }
    }

    @Test
    void skillDamage_canCritButNoBlastConfig_shouldFallbackToUnitCrit() {
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.RED);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.BLUE);
        def.setPhysicalDefense(0);

        // 单位基础暴击：100%
        atk.setCritRate(10000);
        atk.setCritDamage(0);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
        cfg.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
        cfg.setBaseValue(100);

        // 模拟“手写/其他表来源：只设置 canCrit，但未设置 blastRate/blastDamage”
        cfg.setCanCrit(true);
        cfg.setBlastRatePermille(0);
        cfg.setBlastDamageRatePermille(0);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertTrue(r.isCritical());
        // 基准 2.0 倍暴伤：100 -> 200
        assertEquals(200, r.getFinalDamage());
    }
}
