package com.gzc.just.play.last.war.sceneserver.battle.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.ai.AttackState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.ReleaseWay;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleCombatAppService：技能目标语义分流")
class BattleCombatAppServiceTargetingTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    private BattleCombatAppService battleCombatAppService;

    @BeforeEach
    void setUp() {

    }

    @Test
    @DisplayName("对敌技能超出距离时：battle 入口应进入追击施法链")
    void enemySkillShouldQueueWantUseSkillWhenOutOfRange() {
        long playerGuid = 701L;
        long heroGuid = 1701L;
        long enemyPlayerGuid = 702L;
        long enemyGuid = 2701L;

        BattleSession session = prepareSession(40001L, "enemy-chase", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 1, GameObjectCamp.CAMP_1, 0, 0);
        Hero enemy = createHero(enemyGuid, enemyPlayerGuid, 2, GameObjectCamp.CAMP_2, 40, 0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        // 对齐 C++ CheckAttackTarget：技能/普攻目标解析只认锁定目标，不再做半径内自动索敌
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        int skillId = 963101;
        registerSkill(session, skillId, cfg -> {
            cfg.setSkillType(SkillType.SINGLE_TARGET);
            cfg.setCastRange(20f);

            cfg.setCooldownTime(0);
            cfg.setManaCost(0);
            cfg.setCanTargetEnemy(true);
            cfg.setCanTargetAlly(false);
            cfg.setCanTargetSelf(false);
            cfg.setRequiresTarget(true);
            cfg.setReleaseWay(ReleaseWay.NEED_TARGET);
            cfg.setSkillTargetCate(SkillTargetCate.ENEMY);
        });

        battleCombatAppService.attack(playerGuid, skillId);

        HeroAiState heroAi = session.heroAiQueryService().getHeroAi(playerGuid);
        assertTrue(heroAi.isChasingSkill(), "距离不足时应进入追击施法运行态");
        assertEquals(skillId, heroAi.getChaseSkillId());
        assertEquals(enemyGuid, heroAi.getChaseTargetObjGuid());
        assertTrue(QuerySupport.unitQuery().isMoving(hero), "进入追击施法后应开始朝目标移动");
    }

    @Test
    @DisplayName("self 技能无锁敌时：battle 入口应自动落到施法者自己")
    void selfSkillShouldResolveCasterWithoutLockedTarget() {
        long playerGuid = 711L;
        long heroGuid = 1711L;

        BattleSession session = prepareSession(40002L, "self-skill", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 3, GameObjectCamp.CAMP_1, 18, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        int skillId = 963102;
        registerSkill(session, skillId, cfg -> {
            cfg.setSkillType(SkillType.BUFF);
            cfg.setCastRange(0f);
            cfg.setCooldownTime(0);
            cfg.setManaCost(0);
            cfg.setCanTargetEnemy(false);
            cfg.setCanTargetAlly(false);
            cfg.setCanTargetSelf(true);
            cfg.setRequiresTarget(true);
            cfg.setReleaseWay(ReleaseWay.NEED_TARGET);
            cfg.setSkillTargetCate(SkillTargetCate.SELF);
        });

        battleCombatAppService.attack(playerGuid, skillId);

        Skill skill = mustGetSkill(session, heroGuid, skillId);
        assertTrue(skill.getLastCastTime() > 0L, "self 技能应直接起手");
        assertSame(hero, skill.getTarget(), "目标应自动落到施法者自己");
        assertFalse(session.heroAiQueryService().isChasingSkill(playerGuid), "direct start 后不应残留追击施法运行态");
    }

    @Test
    @DisplayName("ally 技能锁定友军时：battle 入口应直接对友军起手")
    void allySkillShouldUseLockedFriendlyTarget() {
        long playerGuid = 721L;
        long heroGuid = 1721L;
        long allyPlayerGuid = 722L;
        long allyGuid = 2721L;

        BattleSession session = prepareSession(40003L, "ally-skill", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 4, GameObjectCamp.CAMP_1, 10, 0);
        Hero ally = createHero(allyGuid, allyPlayerGuid, 5, GameObjectCamp.CAMP_1, 35, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(ally);
        session.getCapabilityBundle().setLockedTarget(playerGuid, allyGuid);

        int skillId = 963103;
        registerSkill(session, skillId, cfg -> {
            cfg.setSkillType(SkillType.HEAL);
            cfg.setCastRange(120f);
            cfg.setCooldownTime(0);
            cfg.setManaCost(0);
            cfg.setCanTargetEnemy(false);
            cfg.setCanTargetAlly(true);
            cfg.setCanTargetSelf(true);
            cfg.setRequiresTarget(true);
            cfg.setReleaseWay(ReleaseWay.NEED_TARGET);
            cfg.setSkillTargetCate(SkillTargetCate.ALL_FRIEND_UNIT);
        });

        battleCombatAppService.attack(playerGuid, skillId);

        Skill skill = mustGetSkill(session, heroGuid, skillId);
        assertTrue(skill.getLastCastTime() > 0L, "锁定友军后应直接起手 ally 技能");
        assertSame(ally, skill.getTarget(), "ally 技能应命中锁定友军");
        assertEquals(allyGuid, session.getLockedTarget(playerGuid), "锁定友军不应被敌方自动选敌链覆盖");
    }

    @Test
    @DisplayName("回城技能 100001：无敌方目标时也应按 no-target 语义直接起手")
    void transHomeSkillShouldStartWithoutEnemyTarget() {
        long playerGuid = 731L;
        long heroGuid = 1731L;

        BattleSession session = prepareSession(40004L, "trans-home", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 6, GameObjectCamp.CAMP_1, 66, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        int transHomeSkillId = 100001;
        registerSkill(session, transHomeSkillId, cfg -> {
            cfg.setSkillType(SkillType.BUFF);
            cfg.setCastRange(0f);
            cfg.setCooldownTime(0);
            cfg.setManaCost(0);
            cfg.setCanTargetEnemy(false);
            cfg.setCanTargetAlly(false);
            cfg.setCanTargetSelf(true);
            cfg.setRequiresTarget(false);
            cfg.setReleaseWay(ReleaseWay.NO_TARGET);
            cfg.setSkillTargetCate(SkillTargetCate.SELF);
        });

        battleCombatAppService.attack(playerGuid, transHomeSkillId);

        Skill skill = mustGetSkill(session, heroGuid, transHomeSkillId);
        assertTrue(skill.getLastCastTime() > 0L, "回城技能应在无敌方目标时直接起手");
        assertNull(skill.getTarget(), "显式 no-target 技能不应再被 battle 入口强行塞入敌方目标");
        assertFalse(session.heroAiQueryService().isChasingSkill(playerGuid), "回城直接起手后不应残留追击施法运行态");
    }

    @Test
    @DisplayName("普通攻击已有锁敌且超距时：battle 入口应进入自动普攻追击态而非直伤")
    void normalAttackShouldEnterAutoAttackPursueWhenOutOfRange() {
        long playerGuid = 741L;
        long heroGuid = 1741L;
        long enemyGuid = 2741L;

        BattleSession session = prepareSession(40005L, "normal-attack-pursue", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 7, GameObjectCamp.CAMP_1, 0, 0);
        Hero enemy = createHero(enemyGuid, 742L, 8, GameObjectCamp.CAMP_2, 220, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        battleCombatAppService.attack(playerGuid, 1001);

        HeroAiState autoAi = session.heroAiQueryService().getHeroAi(playerGuid);
        assertTrue(autoAi.isAutoAttacking(), "普通攻击起手后应建立自动普攻运行态");
        assertEquals(enemyGuid, autoAi.getAutoAttackTargetObjGuid());
        assertEquals(AttackState.PURSUE, autoAi.getAttackState());
        assertTrue(QuerySupport.unitQuery().isMoving(hero), "超距普通攻击应进入追击移动，而不是当场直伤结算");
    }

    @Test
    @DisplayName("锁敌切换时：已有自动普攻运行态应重绑到新目标")
    void lockTargetShouldRetargetExistingAutoAttackRuntime() {
        long playerGuid = 751L;
        long heroGuid = 1751L;
        long enemyOneGuid = 2751L;
        long enemyTwoGuid = 2752L;

        BattleSession session = prepareSession(40006L, "retarget-auto-attack", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 9, GameObjectCamp.CAMP_1, 0, 0);
        Hero enemyOne = createHero(enemyOneGuid, 752L, 10, GameObjectCamp.CAMP_2, 60, 0);
        Hero enemyTwo = createHero(enemyTwoGuid, 753L, 11, GameObjectCamp.CAMP_2, 90, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemyOne);
        session.getCapabilityBundle().registerUnit(enemyTwo);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyOneGuid);
        session.getCapabilityBundle().setAutoAttack(playerGuid, enemyOneGuid, 500L);

        battleCombatAppService.lockTarget(playerGuid, enemyTwoGuid);

        HeroAiState autoAi = session.heroAiQueryService().getHeroAi(playerGuid);
        assertTrue(autoAi.isAutoAttacking());
        assertEquals(enemyTwoGuid, autoAi.getAutoAttackTargetObjGuid(), "切锁敌后自动普攻运行态应重绑到新目标");
        assertEquals(AttackState.PURSUE, autoAi.getAttackState(), "重绑后应回到追击态重新评估距离");
    }

    @Test
    @DisplayName("AUTO 技能无锁定目标时：应按朝向空放，而不是判失败（对齐 C++ SSSkill.cpp:80-84）")
    void autoSkillShouldStartWithoutLockedTarget() {
        long playerGuid = 761L;
        long heroGuid = 1761L;

        BattleSession session = prepareSession(40007L, "auto-skill-no-target", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 12, GameObjectCamp.CAMP_1, 0, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        int skillId = 963104;
        registerSkill(session, skillId, cfg -> {
            cfg.setSkillType(SkillType.SINGLE_TARGET);
            cfg.setCastRange(20f);
            cfg.setCooldownTime(0);
            cfg.setManaCost(0);
            cfg.setCanTargetEnemy(true);
            cfg.setCanTargetAlly(false);
            cfg.setCanTargetSelf(false);
            cfg.setRequiresTarget(true);
            cfg.setReleaseWay(ReleaseWay.AUTO);
            cfg.setSkillTargetCate(SkillTargetCate.ENEMY);
        });

        battleCombatAppService.attack(playerGuid, skillId);

        Skill skill = mustGetSkill(session, heroGuid, skillId);
        assertTrue(skill.getLastCastTime() > 0L, "AUTO 技能无锁定目标时应按朝向空放");
        assertNull(skill.getTarget(), "AUTO 无目标释放时不应被塞入目标");
        assertFalse(session.heroAiQueryService().isChasingSkill(playerGuid), "按朝向空放不应残留追击施法运行态");
    }

    @Test
    @DisplayName("AUTO 技能有锁定敌人时：仍应优先用锁定敌人而不是空放")
    void autoSkillShouldPreferLockedEnemyTarget() {
        long playerGuid = 771L;
        long heroGuid = 1771L;
        long enemyGuid = 2771L;

        BattleSession session = prepareSession(40008L, "auto-skill-locked-enemy", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 13, GameObjectCamp.CAMP_1, 0, 0);
        Hero enemy = createHero(enemyGuid, 772L, 14, GameObjectCamp.CAMP_2, 30, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        int skillId = 963105;
        registerSkill(session, skillId, cfg -> {
            cfg.setSkillType(SkillType.SINGLE_TARGET);
            cfg.setCastRange(60f);
            cfg.setCooldownTime(0);
            cfg.setManaCost(0);
            cfg.setCanTargetEnemy(true);
            cfg.setCanTargetAlly(false);
            cfg.setCanTargetSelf(false);
            cfg.setRequiresTarget(true);
            cfg.setReleaseWay(ReleaseWay.AUTO);
            cfg.setSkillTargetCate(SkillTargetCate.ENEMY);
        });

        battleCombatAppService.attack(playerGuid, skillId);

        Skill skill = mustGetSkill(session, heroGuid, skillId);
        assertTrue(skill.getLastCastTime() > 0L, "AUTO 技能有锁定敌人时应直接起手");
        assertSame(enemy, skill.getTarget(), "AUTO 技能应优先使用锁定敌人");
    }

    @Test
    @DisplayName("NEED_TARGET 技能无锁定目标时：仍应判失败，不受 AUTO 空放口径影响")
    void needTargetSkillShouldStayInvalidWithoutLockedTarget() {
        long playerGuid = 781L;
        long heroGuid = 1781L;

        BattleSession session = prepareSession(40009L, "need-target-no-target", playerGuid);
        Hero hero = createHero(heroGuid, playerGuid, 15, GameObjectCamp.CAMP_1, 0, 0);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);

        int skillId = 963106;
        registerSkill(session, skillId, cfg -> {
            cfg.setSkillType(SkillType.SINGLE_TARGET);
            cfg.setCastRange(20f);
            cfg.setCooldownTime(0);
            cfg.setManaCost(0);
            cfg.setCanTargetEnemy(true);
            cfg.setCanTargetAlly(false);
            cfg.setCanTargetSelf(false);
            cfg.setRequiresTarget(true);
            cfg.setReleaseWay(ReleaseWay.NEED_TARGET);
            cfg.setSkillTargetCate(SkillTargetCate.ENEMY);
        });

        battleCombatAppService.attack(playerGuid, skillId);

        Skill skill = mustGetSkill(session, heroGuid, skillId);
        assertEquals(0L, skill.getLastCastTime(), "NEED_TARGET 技能无锁定目标时不应起手");
        assertFalse(session.heroAiQueryService().isChasingSkill(playerGuid), "判失败后不应残留追击施法运行态");
    }

    private BattleSession prepareSession(long battleId, String battleName, long playerGuid) {
        BattleSession session = BattleSessions.create(battleId, battleName);
        session.addPlayer(playerGuid, "P" + playerGuid);
        session.runtimeState().setCurrentBattleTimeMillis(1_000L);

        BattleInfo battleInfo = new BattleInfo();

        battleInfo.setBattleId(battleId);
        BattleInfoServices.SERVICE.setStatus(battleInfo, BattleState.IN_PROGRESS);
        session.runtimeState().setBattleInfo(battleInfo);
        battleCombatAppService = new BattleCombatAppService(session.getCapabilityBundle(),
            QuerySupport.unitQuery(), new GameUnitWriteDao(new SkillStateAccessImpl()),
            new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao()),
            BattleInfoServices.SERVICE, new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
                new ProcessGameUnitQueryDao(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                new ProcessPositionQueryDao()),
                QuerySupport.unitQuery(),
                new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao()),
                new GameUnitQueryService(new SkillStateService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                new CampRelationService(new ProcessGameObjectCampQueryDao())),
            new HeroSkillChaseService(new BattlePojoQueryDao(),
                new ProcessGameUnitQueryDao(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                new ProcessPositionQueryDao()),
            new TargetSelectionService(new DefaultHatePolicy(),
                new CampRelationService(new ProcessGameObjectCampQueryDao())));
        return session;
    }

    private Hero createHero(long heroGuid,
        long playerGuid,
        int heroTypeId,
        GameObjectCamp camp,
        double x,
        double z) {
        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "H" + heroGuid, "P" + playerGuid, camp, 1000, 1000);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
                new Position(x, 0, z));
        return hero;
    }

    private void registerSkill(BattleSession session, int skillId,
        java.util.function.Consumer<SkillConfig> configurer) {
        SkillConfig cfg = new SkillConfig(skillId, "test-skill-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
            new SkillTypeService());
        if (configurer != null) {
            configurer.accept(cfg);
        }
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(cfg);
    }

    private Skill mustGetSkill(BattleSession session, long heroGuid, int skillId) {
        UnitSkillManagerAccess skillManager = session.getCapabilityBundle().getSkillManager(heroGuid);
        assertNotNull(skillManager, "Hero 应存在 UnitSkillManagerAccess");
        Skill skill = skillManager.getSkill(skillId);
        assertNotNull(skill, "skill 应已被 battle 入口加载");
        return skill;
    }
}
