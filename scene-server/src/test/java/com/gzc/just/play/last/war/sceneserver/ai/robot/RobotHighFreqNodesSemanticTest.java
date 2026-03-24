package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("RobotAi：高频节点语义对齐")
class RobotHighFreqNodesSemanticTest {

    private static final class TestSession extends BattleSession {
        private TestSession(long battleId, String battleName) {
            super(battleId, battleName);
        }
    }

    private static final class TestUnit extends GameUnit {

        private final boolean hero;
        private final boolean soldier;
        private final boolean npc;

        private TestUnit(long objectId,
                         GameObjectType type,
                         GameObjectCamp camp,
                         int maxHealth,
                         boolean hero,
                         boolean soldier,
                         boolean npc) {
            super(objectId, type, camp, maxHealth, 0, 0, 0, 0);
            this.hero = hero;
            this.soldier = soldier;
            this.npc = npc;
        }

        @Override
        protected void checkDeadState() {
            if (getCurrentHealth() <= 0 && !isDead()) {
                die();
            }
        }

        @Override
        public boolean isHero() {
            return hero;
        }

        @Override
        public boolean isSoldier() {
            return soldier;
        }

        @Override
        public boolean isNPC() {
            return npc;
        }
    }

    @Test
    @DisplayName("HasTarget(80025)：应在范围内按类型选最近并写入 LockedTarget")
    void hasTargetShouldLockNearestEnemyHero() {
        TestSession session = new TestSession(20001L, "robot-has-target");

        long playerGuid = 501L;
        long heroGuid = 1501L;
        long enemyHeroNear = 2601L;
        long enemyHeroFar = 2602L;
        long enemyBuilding = 2701L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 0);
        hero.setPosition(new Position(0, 0, 0));

        Hero e1 = new Hero(enemyHeroNear, 999L, 2, "E1", "e", GameObjectCamp.BLUE, 1000, 0);
        e1.setPosition(new Position(10, 0, 0));

        Hero e2 = new Hero(enemyHeroFar, 998L, 2, "E2", "e", GameObjectCamp.BLUE, 1000, 0);
        e2.setPosition(new Position(30, 0, 0));

        TestUnit b = new TestUnit(enemyBuilding, GameObjectType.BUILDING, GameObjectCamp.BLUE, 2000, false, false, true);
        b.setPosition(new Position(5, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(e1);
        session.registerUnit(e2);
        session.registerUnit(b);

        // radiusFactor=1 => 100；targetType=2 => 敌方英雄
        RobotHasTargetCondition cond = new RobotHasTargetCondition("HasTarget", 1, 2);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16), "应能找到敌方英雄");

        Long locked = session.getLockedTarget(playerGuid);
        assertNotNull(locked);
        assertEquals(enemyHeroNear, locked.longValue(), "应锁定最近的敌方英雄");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(enemyHeroNear, "end");
        session.unregisterUnit(enemyHeroFar, "end");
        session.unregisterUnit(enemyBuilding, "end");
    }

    @Test
    @DisplayName("EnemyHeroHPLower(80024)：应按 LockedTarget 的 HP% 判定")
    void enemyHeroHpLowerShouldCheckPercent() {
        TestSession session = new TestSession(20002L, "robot-hp-lower");

        long playerGuid = 601L;
        long heroGuid = 1601L;
        long enemyGuid = 2601L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 0);
        Hero enemy = new Hero(enemyGuid, 999L, 2, "E", "e", GameObjectCamp.BLUE, 1000, 0);

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(enemy);
        // 注意：registerUnit 会触发 initialize()，会把 currentHealth 重置为 maxHealth；测试里要在注册后再改血量。
        enemy.setCurrentHealth(200);
        session.setLockedTarget(playerGuid, enemyGuid);

        RobotEnemyHeroHPLowerCondition cond = new RobotEnemyHeroHPLowerCondition("EnemyHeroHPLower", 30);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16), "20% < 30% 应成功");

        enemy.setCurrentHealth(500);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16), "50% 不应满足 <30%");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(enemyGuid, "end");
    }

    @Test
    @DisplayName("Attacking(80009)：应等价于“普攻技能处于技能态”")
    void attackingShouldFollowNormalAttackSkillState() {
        Hero hero = new Hero(1701L, 701L, 1, "H", "p", GameObjectCamp.RED, 1000, 0);

        RobotAttackingCondition cond = new RobotAttackingCondition("Attacking");

        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16));

        hero.setSkillSyncState(SkillState.USING, 1001, 0);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16));

        hero.setSkillSyncState(SkillState.USING, 2002, 0);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("BeHurted(80013)：应按时间窗与来源过滤统计受击百分比")
    void beHurtedShouldSumDamageInWindowWithSourceFilter() {
        Hero victim = new Hero(1801L, 801L, 1, "H", "p", GameObjectCamp.RED, 1000, 0);

        // 伪造一个“士兵”攻击者
        TestUnit soldier = new TestUnit(2801L, GameObjectType.SOLDIER, GameObjectCamp.BLUE, 1000, false, true, false);

        long now = System.currentTimeMillis();

        // 2 秒窗内：累积 60 点伤害 => 6% >= 5%
        victim.takeFinalDamageWithPassive(60, soldier, false, false, 60, now - 500);

        RobotBeHurtedCondition anySrc = new RobotBeHurtedCondition("BeHurted", 2, 1, 5);
        assertEquals(ConditionNode.Result.SUCCESS, anySrc.tick(victim, 16));

        // 仅英雄来源：应失败（伤害来自 soldier）
        RobotBeHurtedCondition heroSrc = new RobotBeHurtedCondition("BeHurted", 2, 3, 5);
        assertEquals(ConditionNode.Result.FAILURE, heroSrc.tick(victim, 16));

        // 1 秒窗：把一笔旧伤害放在窗外，不应计入
        victim.takeFinalDamageWithPassive(60, soldier, false, false, 60, now - 2000);
        RobotBeHurtedCondition oneSec = new RobotBeHurtedCondition("BeHurted", 1, 1, 10);
        assertEquals(ConditionNode.Result.FAILURE, oneSec.tick(victim, 16), "1 秒窗内仅剩 60 点 => 6% < 10% 应失败");
    }

    @Test
    @DisplayName("NoEnemyHero(80019)：范围内存在敌方英雄则失败，否则成功")
    void noEnemyHeroShouldFailWhenEnemyHeroInRange() {
        TestSession session = new TestSession(20003L, "robot-no-enemy-hero");

        long playerGuid = 901L;
        long heroGuid = 1901L;
        long enemyHeroGuid = 2901L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 0);
        hero.setPosition(new Position(0, 0, 0));

        Hero enemyHero = new Hero(enemyHeroGuid, 999L, 2, "E", "e", GameObjectCamp.BLUE, 1000, 0);
        enemyHero.setPosition(new Position(20, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(enemyHero);

        RobotNoEnemyHeroCondition cond = new RobotNoEnemyHeroCondition("NoEnemyHero", 1);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16));

        enemyHero.die();
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16));

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(enemyHeroGuid, "end");
    }

    @Test
    @DisplayName("NoEnemy(80026)：范围内存在任意敌方单位则失败")
    void noEnemyShouldFailWhenAnyEnemyInRange() {
        TestSession session = new TestSession(20004L, "robot-no-enemy");

        long playerGuid = 902L;
        long heroGuid = 1902L;
        long enemySoldierGuid = 2902L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 0);
        hero.setPosition(new Position(0, 0, 0));

        TestUnit enemySoldier = new TestUnit(enemySoldierGuid, GameObjectType.SOLDIER, GameObjectCamp.BLUE, 1000, false, true, false);
        enemySoldier.setPosition(new Position(30, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(enemySoldier);

        RobotNoEnemyCondition cond = new RobotNoEnemyCondition("NoEnemy", 1);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16));

        enemySoldier.die();
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16));

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(enemySoldierGuid, "end");
    }

    @Test
    @DisplayName("HasAbsorbMonster(80027)：任一吸附槽有怪物即成功")
    void hasAbsorbMonsterShouldCheckAnySlot() {
        Hero hero = new Hero(1903L, 903L, 1, "H", "p", GameObjectCamp.RED, 1000, 0);

        RobotHasAbsorbMonsterCondition cond = new RobotHasAbsorbMonsterCondition("HasAbsorbMonster");
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16));

        hero.setAbsorbSlot(1, 31001, 7001);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("Absorbing(80033)：技能态运行且锁定野怪时成功")
    void absorbingShouldRequireRunningSkillStateAndLockedWildNpc() {
        TestSession session = new TestSession(20005L, "robot-absorbing");

        long playerGuid = 903L;
        long heroGuid = 1904L;
        long monsterGuid = 2904L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 0);
        NPC monster = new NPC(monsterGuid, 30001, "M", GameObjectCamp.MONSTER, 500, 0, 10, 0, 1) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(monster);
        session.setLockedTarget(playerGuid, monsterGuid);

        RobotAbsorbingCondition cond = new RobotAbsorbingCondition("Absorbing");
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16), "未进入技能运行态时应失败");

        hero.setSkillSyncState(SkillState.USING, 90009, monsterGuid);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16), "技能运行中且锁定野怪时应成功");

        hero.clearSkillSyncState();
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16), "清除技能态后应失败");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(monsterGuid, "end");
    }

    @Test
    @DisplayName("HasCpForAbsorb(80044)：应校验锁定野怪与个人CP门槛")
    void hasCpForAbsorbShouldCheckLockedWildNpcAndPersonalCp() {
        TestSession session = new TestSession(20006L, "robot-has-cp-for-absorb");

        long playerGuid = 904L;
        long heroGuid = 1905L;
        long monsterGuid = 2905L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 0);
        NPC monster = new NPC(monsterGuid, 30002, "M", GameObjectCamp.MONSTER, 500, 0, 10, 0, 1) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(monster);
        session.setLockedTarget(playerGuid, monsterGuid);

        RobotHasCpForAbsorbCondition cond = new RobotHasCpForAbsorbCondition("HasCpForAbsorb");

        hero.setPersonalCp(0);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16), "个人 CP 不足应失败");

        hero.setPersonalCp(1);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16), "个人 CP 达到门槛应成功");

        session.setLockedTarget(playerGuid, 0L);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16), "无锁定目标应失败");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(monsterGuid, "end");
    }

    @Test
    @DisplayName("HasSelfAltar(80028)：应按己方祭坛与有无怪状态过滤并锁定目标")
    void hasSelfAltarShouldFilterByCampAndAltarMonsterState() {
        TestSession session = new TestSession(20007L, "robot-has-self-altar");

        long playerGuid = 905L;
        long heroGuid = 1906L;
        long allyAltarGuid = 2906L;
        long enemyAltarGuid = 2907L;

        Hero hero = new Hero(heroGuid, playerGuid, 1, "H", "p", GameObjectCamp.RED, 1000, 0);
        hero.setPosition(new Position(0, 0, 0));

        int altarNpcTypeId = 39001;
        UnitConfigManager.UnitConfig altarCfg = new UnitConfigManager.UnitConfig();
        altarCfg.npcCate = 3;
        altarCfg.npcCateChild = 10;
        UnitConfigManager.getInstance().registerNpcConfig(altarNpcTypeId, altarCfg);

        NPC enemyAltar = new NPC(enemyAltarGuid, altarNpcTypeId, "EnemyAltar", GameObjectCamp.BLUE, 1000, 0, 0, 0, 0) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        enemyAltar.setPosition(new Position(5, 0, 0));

        NPC allyAltar = new NPC(allyAltarGuid, altarNpcTypeId, "AllyAltar", GameObjectCamp.RED, 1000, 0, 0, 0, 0) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        allyAltar.setPosition(new Position(10, 0, 0));

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(enemyAltar);
        session.registerUnit(allyAltar);

        RobotHasSelfAltarCondition needHasMonster = new RobotHasSelfAltarCondition("HasSelfAltar", 1, 2);
        assertEquals(ConditionNode.Result.FAILURE, needHasMonster.tick(hero, 16), "己方祭坛无怪时应失败");

        allyAltar.setHoldNpcState(true, 31001, playerGuid);
        assertEquals(ConditionNode.Result.SUCCESS, needHasMonster.tick(hero, 16), "己方祭坛有怪时应成功");
        assertEquals(allyAltarGuid, session.getLockedTarget(playerGuid), "应锁定己方祭坛，不应选敌方祭坛");

        RobotHasSelfAltarCondition needNoMonster = new RobotHasSelfAltarCondition("HasSelfAltar", 1, 1);
        assertEquals(ConditionNode.Result.FAILURE, needNoMonster.tick(hero, 16), "祭坛有怪时，不应满足无怪过滤");

        allyAltar.clearHoldNpcState();
        assertEquals(ConditionNode.Result.SUCCESS, needNoMonster.tick(hero, 16), "祭坛无怪时应满足无怪过滤");

        session.unregisterUnit(heroGuid, "end");
        session.unregisterUnit(allyAltarGuid, "end");
        session.unregisterUnit(enemyAltarGuid, "end");
    }

    @Test
    @DisplayName("Random(80029)：阈值极值应稳定命中")
    void randomShouldRespectThresholdAtEdgeValues() {
        Hero hero = new Hero(1907L, 906L, 1, "H", "p", GameObjectCamp.RED, 1000, 0);

        RobotRandomCondition always = new RobotRandomCondition("Random", 0);
        assertEquals(ConditionNode.Result.SUCCESS, always.tick(hero, 16));

        RobotRandomCondition never = new RobotRandomCondition("Random", 101);
        assertEquals(ConditionNode.Result.FAILURE, never.tick(hero, 16));
    }

    @Test
    @DisplayName("LevelBigger(80030)：应按英雄等级门槛判定")
    void levelBiggerShouldCheckHeroLevel() {
        Hero hero = new Hero(1908L, 907L, 1, "H", "p", GameObjectCamp.RED, 1000, 0);

        RobotLevelBiggerCondition cond = new RobotLevelBiggerCondition("LevelBigger", 3);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16));

        hero.setLevel(3);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16));
    }

    @Test
    @DisplayName("CpBigger(80031)：应按个人CP门槛判定")
    void cpBiggerShouldCheckPersonalCp() {
        Hero hero = new Hero(1909L, 908L, 1, "H", "p", GameObjectCamp.RED, 1000, 0);

        RobotCpBiggerCondition cond = new RobotCpBiggerCondition("CpBigger", 2);
        assertEquals(ConditionNode.Result.FAILURE, cond.tick(hero, 16));

        hero.setPersonalCp(2);
        assertEquals(ConditionNode.Result.SUCCESS, cond.tick(hero, 16));
    }
}



