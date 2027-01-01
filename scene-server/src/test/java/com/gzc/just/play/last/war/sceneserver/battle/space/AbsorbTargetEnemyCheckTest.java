package com.gzc.just.play.last.war.sceneserver.battle.space;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAbsorbingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasCpForAbsorbCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMonsterTypeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 吸附野怪目标两层判定的对抗测试。
 * <p>
 * 5 处吸附 / 野怪条件在既有野怪标记（对齐 C++ {@code IfWildNPC()} 的 Java 阵营近似）之后追加
 * {@code new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(target,
     hero)} 敌对校验（对齐 C++ {@code CFunction::IfEnemy}，
 * {@code SSAI_Hero.cpp:338}），完整复刻两层，而非把野怪标记替换成敌对判定。
 * <p>
 * 纯语义用例锁住 {@code CFunction::IfEnemy} 的奇偶分组边界；真实 {@code tick()} 端点用例锁住
 * 「两层并列」——与英雄敌对但非野怪标记的 NPC（CAMP_2 / CAMP_4 / CAMP_6 敌方士兵）仍被
 * 野怪标记层拒绝，防止未来回退成「仅以敌对关系替代野怪标记」的替换口径。
 */
@DisplayName("吸附目标两层判定（野怪标记 + 敌对关系）")
class AbsorbTargetEnemyCheckTest {

    /** 测试用玩家 guid。 */
    private static final long PLAYER_GUID = 950L;

    /** 测试用英雄 objGuid。 */
    private static final long HERO_GUID = 1950L;

    private static GameUnit unitWithCamp(GameObjectCamp camp) {
        GameUnit unit = mock(GameUnit.class);
        when(unit.getCamp()).thenReturn(camp);
        return unit;
    }

    private static BattleSession newSession() {
        return BattleSessions.create(20030L, "absorb-target-two-layer");
    }

    private static Hero newHero(BattleSession session) {
        return new Hero(HERO_GUID, PLAYER_GUID, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0,
            session.getCapabilityBundle());
    }

    private static NPC newNpc(BattleSession session, long guid, int typeId, GameObjectCamp camp) {
        return new NPC(guid, typeId, "M", camp, 500, 0, 10, 0, 1, session.getCapabilityBundle()) {
            // 匿名内部类
        };
    }

    private static void lock(BattleSession session, Hero hero, NPC target) {
        session.getCapabilityBundle().bindPlayerHeroObjGuid(PLAYER_GUID, HERO_GUID);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);
        session.getCapabilityBundle().setLockedTarget(PLAYER_GUID, target.getObjectId());
    }

    @Test
    @DisplayName("ALL_ENEMY 野怪与 CAMP_1..6 英雄均敌对（追加校验恒真，行为不变）")
    void wildMonsterShouldBeEnemyToAllHeroCamps() {
        GameUnit wildMonster = unitWithCamp(GameObjectCamp.ALL_ENEMY);
        for (GameObjectCamp camp : GameObjectCamp.values()) {
            if (camp.getCode() >= 1 && camp.getCode() <= 6) {
                assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(wildMonster,
                    unitWithCamp(camp)),
                    "ALL_ENEMY 野怪应与 " + camp + " 英雄敌对");
            }
        }
    }

    @Test
    @DisplayName("同奇偶不同阵营目标不敌对（对齐 C++ 奇偶分组）")
    void sameParityCampsShouldNotBeEnemy() {
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.CAMP_1), unitWithCamp(GameObjectCamp.CAMP_3)));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.CAMP_1), unitWithCamp(GameObjectCamp.CAMP_5)));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.CAMP_2), unitWithCamp(GameObjectCamp.CAMP_4)));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.CAMP_2), unitWithCamp(GameObjectCamp.CAMP_6)));
    }

    @Test
    @DisplayName("ALL_PEACE / 同阵营 / 两侧 ALL_ENEMY 自反均不敌对")
    void neutralSameCampAndBothAllEnemyShouldNotBeEnemy() {
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.ALL_PEACE), unitWithCamp(GameObjectCamp.CAMP_1)));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.CAMP_1), unitWithCamp(GameObjectCamp.CAMP_1)));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.ALL_ENEMY), unitWithCamp(GameObjectCamp.ALL_ENEMY)));
    }

    @Test
    @DisplayName("普通阵营敌对关系按 C++ 奇偶分组判定")
    void plainCampEnemyRelationShouldFollowCppIfEnemy() {
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.CAMP_2), unitWithCamp(GameObjectCamp.CAMP_1)));
        assertFalse(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(
            unitWithCamp(GameObjectCamp.CAMP_2), unitWithCamp(GameObjectCamp.CAMP_2)));
    }

    @Test
    @DisplayName("Absorbing(80033)：敌对但非野怪标记的 NPC 仍被野怪标记层拒绝")
    void absorbingShouldRejectEnemyNpcWithoutWildMonsterMark() {
        BattleSession session = newSession();
        Hero hero = newHero(session);
        NPC wild = newNpc(session, 2950L, 30010, GameObjectCamp.ALL_ENEMY);
        lock(session, hero, wild);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(hero,
            SkillState.USING, 90009,
            wild.getObjectId());

        RobotAbsorbingCondition cond = new RobotAbsorbingCondition("Absorbing", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16),
            "野怪标记 + 敌对关系两层齐备，技能运行态应放行");

        for (GameObjectCamp camp : new GameObjectCamp[]{
            GameObjectCamp.CAMP_2, GameObjectCamp.CAMP_4, GameObjectCamp.CAMP_6}) {
            NPC enemyNpc = newNpc(session, 2960L + camp.getCode(), 30010, camp);
            session.getCapabilityBundle().registerUnit(enemyNpc);
            session.getCapabilityBundle().setLockedTarget(PLAYER_GUID, enemyNpc.getObjectId());
            assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(enemyNpc, hero),
                camp + " 应与 CAMP_1 英雄敌对");
            assertEquals(Result.FAILURE, cond.tick(hero, 16),
                camp + " 敌对但非野怪标记，仍应被野怪标记层拒绝");
        }
    }

    @Test
    @DisplayName("HasCpForAbsorb(80044)：CP 充足但非野怪标记的敌对 NPC 仍被拒绝")
    void hasCpForAbsorbShouldRejectEnemyNpcWithoutWildMonsterMark() {
        BattleSession session = newSession();
        Hero hero = newHero(session);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPersonalCp(hero, 100);

        int typeId = 30020;
        UnitConfig cfg = new UnitConfig();
        cfg.absorbConsumeCp = 1;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(typeId, cfg);

        NPC wild = newNpc(session, 2970L, typeId, GameObjectCamp.ALL_ENEMY);
        lock(session, hero, wild);
        RobotHasCpForAbsorbCondition cond = new RobotHasCpForAbsorbCondition("HasCpForAbsorb", RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16),
            "野怪两层齐备且 CP 充足应放行");

        NPC enemyNpc = newNpc(session, 2971L, typeId, GameObjectCamp.CAMP_2);
        session.getCapabilityBundle().registerUnit(enemyNpc);
        session.getCapabilityBundle().setLockedTarget(PLAYER_GUID, enemyNpc.getObjectId());
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(enemyNpc, hero),
            "CAMP_2 目标应与 CAMP_1 英雄敌对");
        assertEquals(Result.FAILURE, cond.tick(hero, 16),
            "CP 充足但非野怪标记，仍应被野怪标记层拒绝");
    }

    @Test
    @DisplayName("MonsterType(80042)：体型匹配但非野怪标记的敌对 NPC 仍被拒绝")
    void monsterTypeShouldRejectEnemyNpcWithoutWildMonsterMark() {
        BattleSession session = newSession();
        Hero hero = newHero(session);

        int typeId = 30030;
        UnitConfig cfg = new UnitConfig();
        cfg.npcCate = 1;
        cfg.npcCateChild = 3;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(typeId, cfg);

        NPC wild = newNpc(session, 2980L, typeId, GameObjectCamp.ALL_ENEMY);
        lock(session, hero, wild);
        RobotMonsterTypeCondition cond = new RobotMonsterTypeCondition("MonsterType", 1, RobotNodeDeps.create());
        assertEquals(Result.SUCCESS, cond.tick(hero, 16),
            "small 野怪两层齐备应放行");

        NPC enemyNpc = newNpc(session, 2981L, typeId, GameObjectCamp.CAMP_2);
        session.getCapabilityBundle().registerUnit(enemyNpc);
        session.getCapabilityBundle().setLockedTarget(PLAYER_GUID, enemyNpc.getObjectId());
        assertTrue(new CampRelationService(new ProcessGameObjectCampQueryDao()).isEnemy(enemyNpc, hero),
            "CAMP_2 目标应与 CAMP_1 英雄敌对");
        assertEquals(Result.FAILURE, cond.tick(hero, 16),
            "体型匹配但非野怪标记，仍应被野怪标记层拒绝");
    }
}
