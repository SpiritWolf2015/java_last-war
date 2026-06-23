package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@DisplayName("BattleSessionRuntimeFactory：创建与刷新 runtime")
class BattleSessionRuntimeFactoryTest {

    @Test
    @DisplayName("createStartedRuntime 应创建并启动 battle session")
    void createStartedRuntimeShouldStartSession() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(navMapManager);

        BattleSessionRuntimeFactory.BattleRuntime runtime = factory.createStartedRuntime(
                9401L,
                BattleInfo.BattleType.MATCH, // 匹配战斗
                0,
                10,
                null,
                (battleId, msg, otherMsgId) -> {
                },
                (guid, otherMsgId, payload) -> true
        );

        BattleSession session = runtime.getBattleSession();
        try {
            assertNotNull(runtime.getBattleInfo());
            assertEquals(9401L, runtime.getBattleInfo().getBattleId());
            assertEquals(BattleState.SELECTING_HERO, runtime.getBattleInfo().getStatus());
            assertTrue(session.isRunning());
            assertNotNull(session.getProcessingThread());
        } finally {
            session.stop();
        }
    }

    @Test
    @DisplayName("refreshExistingRuntime 应刷新 battle 元信息")
    void refreshExistingRuntimeShouldRefreshBattleInfo() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        BattleSessionRuntimeFactory factory = new BattleSessionRuntimeFactory(navMapManager);

        BattleInfo battleInfo = new BattleInfo();
        battleInfo.setBattleId(9402L);
        BattleSession session = new BattleSession(9402L, "runtime-refresh");

        factory.refreshExistingRuntime(
                battleInfo,
                session,
                BattleInfo.BattleType.FREE, // 自由战斗（原 PVE）
                0,
                6,
                null,
                (battleId, msg, otherMsgId) -> {
                },
                (guid, otherMsgId, payload) -> true
        );

        assertEquals(BattleInfo.BattleType.FREE, battleInfo.getBattleType());
        assertEquals(6, battleInfo.getMaxPlayers());
        assertEquals(Integer.valueOf(0), battleInfo.getMapId());
        assertEquals(Integer.valueOf(0), session.getMapId());
    }
}
