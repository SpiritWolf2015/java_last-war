package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

class BattleRandomInjectionTest {

    @Test
    void skillEffectFactory_triggerChance_shouldUseBattleSessionRandomSeed() {
        BattleSession session = BattleSessions.create(777L, "rng-test");

        Hero caster = new Hero(770001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(caster);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(90001);
        cfg.setEffectName("rng-prob");
        cfg.setEffectType(EffectType.BUFF);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setTargetType(TargetType.SELF);
        cfg.setTriggerChance(0.5f);

        long seed = 12345L;
        session.setRandomSeed(seed);

        SkillEffect effect =
            QuerySupport.factory().createEffect(cfg, caster, Collections.singletonList(caster), 1000);

        Random r = new Random(seed);
        boolean expectedCreated = !(cfg.getTriggerChance() < 1.0f && r.nextFloat() > cfg.getTriggerChance());
        assertEquals(expectedCreated, effect != null);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
    }
}
