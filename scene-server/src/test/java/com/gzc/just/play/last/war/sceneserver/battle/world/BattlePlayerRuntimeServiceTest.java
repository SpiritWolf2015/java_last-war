package com.gzc.just.play.last.war.sceneserver.battle.world;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Battle 玩家运行态拆分回归")
class BattlePlayerRuntimeServiceTest {

    @Test
    @DisplayName("应维护玩家与英雄绑定、锁定目标和 observer 状态")
    void shouldManagePlayerBindingsLockedTargetAndObserverState() {
        BattlePlayerRuntimeService service = new BattlePlayerRuntimeService();
        long playerGuid = 101L;
        long oldHeroGuid = 1001L;
        long newHeroGuid = 1002L;
        long targetGuid = 2001L;

        service.bindPlayerHeroObjGuid(playerGuid, oldHeroGuid);
        assertEquals(oldHeroGuid, service.getPlayerHeroObjGuid(playerGuid));
        assertEquals(playerGuid, service.resolvePlayerGuidByHeroObjGuid(oldHeroGuid));

        service.bindPlayerHeroObjGuid(playerGuid, newHeroGuid);
        assertEquals(newHeroGuid, service.getPlayerHeroObjGuid(playerGuid));
        assertNull(service.resolvePlayerGuidByHeroObjGuid(oldHeroGuid), "旧英雄反查应被移除");
        assertEquals(playerGuid, service.resolvePlayerGuidByHeroObjGuid(newHeroGuid));

        service.setLockedTarget(playerGuid, targetGuid);
        assertEquals(targetGuid, service.getLockedTarget(playerGuid));
        service.setLockedTarget(playerGuid, 0L);
        assertNull(service.getLockedTarget(playerGuid), "传入 0 应清空锁定目标");

        service.setWantUseSkill(playerGuid, 7001, targetGuid, 12.5, 34.5, 1234L);
        HeroSkillChaseRuntime chase = service.getWantUseSkill(playerGuid);
        assertNotNull(chase);
        assertEquals(7001, chase.getSkillId());
        assertEquals(targetGuid, chase.getTargetObjGuid());
        assertEquals(12.5, chase.getTargetX());
        assertEquals(34.5, chase.getTargetZ());
        assertEquals(1234L, chase.getLastMoveIssueTimeMillis());
        service.refreshWantUseSkillMoveTarget(playerGuid, 18.5, 40.5, 2234L);
        assertEquals(18.5, chase.getTargetX());
        assertEquals(40.5, chase.getTargetZ());
        assertEquals(2234L, chase.getLastMoveIssueTimeMillis());
        service.clearWantUseSkill(playerGuid);
        assertNull(service.getWantUseSkill(playerGuid));

        service.setMoveByPath(playerGuid, 2, 5, false, 3234L);
        HeroMoveByPathRuntime moveByPath = service.getMoveByPath(playerGuid);
        assertNotNull(moveByPath);
        assertEquals(2, moveByPath.getPathIndex());
        assertEquals(5, moveByPath.getNodeIndex());
        assertFalse(moveByPath.isForward());
        assertEquals(3234L, moveByPath.getLastMoveIssueTimeMillis());
        service.clearMoveByPath(playerGuid);
        assertNull(service.getMoveByPath(playerGuid));

        service.setAutoAttack(playerGuid, targetGuid, 4234L);
        HeroAutoAttackRuntime autoAttack = service.getAutoAttack(playerGuid);
        assertNotNull(autoAttack);
        assertEquals(targetGuid, autoAttack.getTargetObjGuid());
        assertEquals(4234L, autoAttack.getStartedAtMillis());
        service.clearAutoAttack(playerGuid);
        assertNull(service.getAutoAttack(playerGuid));

        service.setStandAttack(playerGuid, 5234L);
        HeroStandAttackRuntime standAttack = service.getStandAttack(playerGuid);
        assertNotNull(standAttack);
        assertEquals(playerGuid, standAttack.getPlayerGuid());
        assertEquals(5234L, standAttack.getStartedAtMillis());
        service.setStandAttack(playerGuid, 6234L);
        assertEquals(6234L, standAttack.getStartedAtMillis(), "重复进入站立普攻尾态时应刷新时间戳");
        service.clearStandAttack(playerGuid);
        assertNull(service.getStandAttack(playerGuid));

        service.setPlayerObserver(playerGuid, true);



        assertTrue(service.isPlayerObserver(playerGuid));
        service.setPlayerObserver(playerGuid, false);
        assertFalse(service.isPlayerObserver(playerGuid));

        service.initHeroRuntime(newHeroGuid, 1, 13001, 10, 20, 30);
        assertNotNull(service.getHeroRuntime(newHeroGuid));

        service.removePlayer(playerGuid);
        assertNull(service.getPlayerHeroObjGuid(playerGuid));
        assertNull(service.resolvePlayerGuidByHeroObjGuid(newHeroGuid));
        assertNull(service.getLockedTarget(playerGuid));
        assertFalse(service.isPlayerObserver(playerGuid));
        assertNull(service.getHeroRuntime(newHeroGuid), "玩家离场时应回收其 HeroRuntime");

    }

    @Test
    @DisplayName("应维护 HeroRuntime 初始化与位置更新")
    void shouldManageHeroRuntimeLifecycle() {
        BattlePlayerRuntimeService service = new BattlePlayerRuntimeService();
        long heroGuid = 3001L;

        service.initHeroRuntime(heroGuid, 1, 13001, 10, 20, 30);

        HeroRuntime runtime = service.getHeroRuntime(heroGuid);
        assertNotNull(runtime);
        assertEquals(heroGuid, runtime.getGuid());
        assertEquals(1, runtime.getCamp());
        assertEquals(13001, runtime.getHeroTypeId());
        assertEquals(10, runtime.getBornX());
        assertEquals(20, runtime.getBornZ());
        assertEquals(30, runtime.getBornAngle());
        assertEquals(10, runtime.getX());
        assertEquals(20, runtime.getZ());
        assertEquals(30, runtime.getAngle());

        service.updateHeroPos(heroGuid, 44, 55, 66);
        assertEquals(44, runtime.getX());
        assertEquals(55, runtime.getZ());
        assertEquals(66, runtime.getAngle());
        assertEquals(1, service.getAllHeroRuntimes().size());
    }
}
