package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("MOVE 瞬时位移：目标点阻挡时沿原路径回退")
class MoveEffectInstantPathLandingTest {

    @Test
    @DisplayName("Absolute speed<=0：应优先沿路径退回首个可落点，而不是横向跳格")
    void absoluteInstantMoveShouldBacktrackAlongPathWhenTargetBlocked() {
        int w = 5;
        int h = 1;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        blocked.set(2, Boolean.TRUE);
        GridNavMap map = new GridNavMap(0, 0, 1.0, w, h, blocked, null);

        BattleSession session = BattleSessions.create(94001L, "move-instant-path");
        session.setNavMap(map);

        Hero caster = new Hero(9400101L, 1L, 1, "Caster", "caster", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(caster, map);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(caster,
            new Position(0.5, 0, 0.5));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setDirection(caster,
            new Vector3(1, 0, 0));
        session.getCapabilityBundle().registerUnit(caster);

        Hero target = new Hero(9400102L, 2L, 1, "Target", "target", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(target,
            new Position(2.5, 0, 0.5));

        try {
            EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService());
            cfg.setEffectId(94011);
            cfg.setEffectName("instant-move-path");
            cfg.setEffectType(EffectType.MOVE);
            cfg.setEffectCategory(EffectCategory.DIRECT);
            cfg.setTargetType(TargetType.ENEMY);
            cfg.setMoveType(2); // MOVE_TYPE_ABSOLUTE
            cfg.setMoveToTargetType(2); // MOVE_TO_TARGET
            cfg.setMoveSpeed(0);

            BattleEffectFactory factory = QuerySupport.factory();
            factory.bindAccessFallback(QuerySupport.access());
            SkillEffect effect =
                factory.createEffect(cfg, caster, Collections.singletonList(target), 1_000L);
            assertNotNull(effect);
            effect.begin();

            assertFalse(session.spaceService().isStaticBlockedAt(caster.getPosX(), caster.getPosZ()));
            assertTrue(caster.getPosX() < 2.0, "瞬时 MOVE 应停在阻挡边界之前");
            assertTrue(caster.getPosX() > 1.8, "瞬时 MOVE 应沿原路径贴近边界，而不是横向跳格");
            assertEquals(0.5, caster.getPosZ(), 1e-6);
        } finally {
            session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-cleanup");
        }
    }
}
