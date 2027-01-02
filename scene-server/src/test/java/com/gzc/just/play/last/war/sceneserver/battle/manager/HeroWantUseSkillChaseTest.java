package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

@DisplayName("Hero want-use-skill：锁定目标与持续追击施法")
class HeroWantUseSkillChaseTest {

    @Test
    @DisplayName("距离不足时应进入持续追击，进入施法距离后自动起手")
    void shouldChaseLockedTargetUntilSkillCanStart() {
        BattleSession session = BattleSessions.create(9301L, "hero-want-use-skill");
        long playerGuid = 801L;
        long enemyPlayerGuid = 802L;
        long heroGuid = 1801L;
        long enemyGuid = 2801L;

        session.addPlayer(playerGuid, "P1");
        session.addPlayer(enemyPlayerGuid, "P2");

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p1", GameObjectCamp.CAMP_1, 1000, 1000);
        Hero enemy = new Hero(enemyGuid, enemyPlayerGuid, 2, "E", "p2", GameObjectCamp.CAMP_2, 1000, 1000);

        SkillConfig cfg = session.getCapabilityBundle().getSkillConfig().getAllSkillConfigs().values().stream()
            .filter(c -> c != null)
            .filter(c -> c.getSkillId() > 0)
            .filter(c -> c.getSkillType() != SkillType.NORMAL_ATTACK)
            .filter(c -> c.getSkillId() != 100001)
            .filter(SkillConfig::isCanTargetEnemy)
            .filter(SkillConfig::isRequiresTarget)
            .filter(c -> c.getCastRange() > 0f)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No enemy-target skill config for chase-cast test"));

        float castRange = cfg.getCastRange();
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(castRange + 20.0f, 0, 0));

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        UnitSkillManagerAccess skillManager = session.getCapabilityBundle().getSkillManager(heroGuid);
        assertNotNull(skillManager, "Hero 应存在 UnitSkillManagerAccess");
        skillManager.ensureSkill(cfg.getSkillId());

        session.getCapabilityBundle().setWantUseSkill(playerGuid, cfg.getSkillId(), enemyGuid,
            enemy.getPosX(), enemy.getPosZ(), 1000L);
        session.startBattle();

        session.getLifecycleCoordinator().processActorTick(1050L);
        assertTrue(QuerySupport.unitQuery().isMoving(hero), "距离不足时应进入持续追击移动");
        assertTrue(session.heroAiQueryService().isChasingSkill(playerGuid), "追击施法运行态应保留");

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(enemy.getPosX() - Math.max(1.0, castRange / 2.0), 0, 0));
        QuerySupport.unitQuery().getMovementAccess(hero).stopMove(hero, false);

        session.getLifecycleCoordinator().processActorTick(1100L);

        Skill skill = skillManager.getSkill(cfg.getSkillId());
        assertNotNull(skill);
        assertTrue(skill.getLastCastTime() > 0, "进入施法距离后应自动起手技能");
        assertFalse(session.heroAiQueryService().isChasingSkill(playerGuid), "技能成功起手后应清空追击施法运行态");
    }
}
