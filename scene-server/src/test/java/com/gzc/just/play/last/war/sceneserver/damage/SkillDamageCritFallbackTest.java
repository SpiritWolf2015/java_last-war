package com.gzc.just.play.last.war.sceneserver.damage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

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
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

class SkillDamageCritFallbackTest {

    private static class TestUnit extends GameUnit {
        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0);
        }

    }

    @Test
    void skillDamage_canCritButNoBlastConfig_shouldNotFallbackToUnitCrit() {
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2);
        def.setPhysicalDefense(0);

        // 单位基础暴击：100%
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritRate(atk, 10000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritDamage(atk, 0);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(EffectDamageType.PHYSICAL);
        cfg.setBaseValue(100);

        // 对齐文档 03 的 P0 口径：非普攻时“技能暴击”只看 effect 自身 blast 配置，不回退单位暴击属性。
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
        assertFalse(r.isCritical());
        // 对齐 C++：正数 value++（base=100 => 101）
        assertEquals(101, r.getFinalDamage());

    }
}
