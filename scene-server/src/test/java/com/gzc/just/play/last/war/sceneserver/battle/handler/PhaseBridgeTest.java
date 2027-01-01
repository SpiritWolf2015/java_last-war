package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRuntimeStateDao;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("战前 phase 消息处理桥接")
class PhaseBridgeTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleInfo battleInfo;

    @Mock
    private BattleCapabilityBundle capabilityBundle;

    @Mock
    private BattleRuntimeState runtimeState;

    @Mock
    private BattleSpawnSystem spawnSystem;

    @Mock
    private BattleGuideEventService guideEventService;

    /** 批 7 迁出的玩家状态消息服务。 */
    private BattlePlayerStateMessageService playerStateHandler;

    /** 本场战斗阶段上下文。 */
    @Mock
    private BattlePhaseContextAccess context;

    @BeforeEach
    void setUp() {
        playerStateHandler = new BattlePlayerStateMessageService(battleService, capabilityBundle,
            new BattleRuntimeStateDao(runtimeState), spawnSystem, guideEventService,
            BattleInfoServices.SERVICE, BattleUserInfoServices.SERVICE, context, BattleUserInfoServices.DAO);

        when(battleInfo.getBattleId()).thenReturn(101L);
        when(capabilityBundle.getBattleInfo()).thenReturn(battleInfo);
    }

    @Test
    @DisplayName("AskSelectRunePage：应直接桥接到 BattleService.selectRunePage")
    void selectRunePageShouldBridgeToBattleServiceInsideCommand() throws Exception {

        playerStateHandler.handleSelectRunePage(1L, 2);

        verify(battleService).selectRunePage(1L, 2);
    }

    @Test
    @DisplayName("ReportLoadBattleComplete：应直接桥接到 BattleService.markPlayerLoadComplete")
    void loadCompleteShouldBridgeToBattleServiceInsideCommand() throws Exception {

        playerStateHandler.handleLoadBattleComplete(1L);

        verify(battleService).markPlayerLoadComplete(1L, context);
    }

    @Test
    @DisplayName("ReportLoadBattleComplete：Playing 阶段重连应补发世界恢复并清空重连标记")
    void loadCompleteShouldReplayReconnectWorldSnapshotsWhenBattleAlreadyPlaying() throws Exception {
        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setReconnected(true);
        when(battleService.getPlayerBattleStats(1L)).thenReturn(userInfo);
        when(runtimeState.getBattleState()).thenReturn(BattleState.IN_PROGRESS);

        playerStateHandler.handleLoadBattleComplete(1L);

        verify(battleService).markPlayerLoadComplete(1L, context);
        verify(capabilityBundle).sendReconnectWorldSnapshots(1L);
        assertFalse(BattleUserInfoServices.SERVICE.getReconnected(userInfo));
    }
}
