package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.manager.SessionLifecycleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;

@ExtendWith(MockitoExtension.class)
@DisplayName("Battle 玩家成员收口回归")
class BattlePlayerMembershipServiceTest {

    @Mock
    private SightSystem sightSystem;

    @Mock
    private RobotAiSystem robotAiSystem;

    @Test
    @DisplayName("应维护玩家加入离开，并在离场时联动清理 runtime/sight/robotAI")
    void shouldManagePlayerMembershipAndCleanupOnRemove() {
        BattlePlayerRuntimeService runtimeService = new BattlePlayerRuntimeService(new PlayerBindingTable());
        BattlePlayerMembershipService service =
            new BattlePlayerMembershipService(runtimeService, sightSystem, robotAiSystem,
                BattleValueFactoryServices.DAO);
        long battleId = 9001L;
        long playerGuid = 101L;
        long heroGuid = 1001L;

        assertTrue(service.addPlayer(battleId, SessionLifecycleState.PREPARING, playerGuid, "P1"));
        assertTrue(service.containsPlayer(playerGuid));
        assertEquals(1, service.getPlayerCount());
        assertEquals(playerGuid, service.getPlayers().get(0).getPlayerId());

        runtimeService.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        runtimeService.initHeroRuntime(heroGuid, 1, 13001, 10, 20, 30);

        assertTrue(service.removePlayer(battleId, playerGuid));
        assertFalse(service.containsPlayer(playerGuid));
        assertEquals(0, service.getPlayerCount());
        assertNull(runtimeService.getPlayerHeroObjGuid(playerGuid));
        assertNull(runtimeService.getHeroRuntime(heroGuid));
        verify(sightSystem).onPlayerRemoved(playerGuid);
        verify(robotAiSystem).onPlayerRemoved(playerGuid);
    }

    @Test
    @DisplayName("应拒绝非 PREPARING 入场与重复入场")
    void shouldRejectDuplicateOrNonPreparingPlayers() {
        BattlePlayerMembershipService service =
            new BattlePlayerMembershipService(new BattlePlayerRuntimeService(new PlayerBindingTable()),
                sightSystem, robotAiSystem, BattleValueFactoryServices.DAO);
        long battleId = 9002L;
        long playerGuid = 102L;

        assertFalse(service.addPlayer(battleId, SessionLifecycleState.IN_PROGRESS, playerGuid, "P2"));
        assertTrue(service.addPlayer(battleId, SessionLifecycleState.PREPARING, playerGuid, "P2"));
        assertFalse(service.addPlayer(battleId, SessionLifecycleState.PREPARING, playerGuid, "P2"));
        assertEquals(1, service.getPlayerCount());
    }

    @Test
    @DisplayName("AI 标记查询应透传到 RobotAiSystem")
    void shouldDelegateAiFlagsToRobotAiSystem() {
        BattlePlayerMembershipService service =
            new BattlePlayerMembershipService(new BattlePlayerRuntimeService(new PlayerBindingTable()),
                sightSystem, robotAiSystem, BattleValueFactoryServices.DAO);
        long playerGuid = 103L;

        service.setPlayerIsAi(playerGuid, true);
        verify(robotAiSystem).setPlayerIsAi(playerGuid, true);

        when(robotAiSystem.isPlayerAi(playerGuid)).thenReturn(true);
        assertTrue(service.isPlayerAi(playerGuid));
    }
}
