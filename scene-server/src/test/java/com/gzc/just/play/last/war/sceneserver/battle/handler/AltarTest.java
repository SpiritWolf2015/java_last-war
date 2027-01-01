package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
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
@DisplayName("16397 祭坛业务消息路由")
class AltarTest {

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
    @DisplayName("16397 应路由到 BattleSpawnSystem.reportAltarStrawSolder")
    void reportAltarStrawSolderShouldRouteToSpawnSystem() {
        GCToSS.ReportAltarStrawSolder msg = GCToSS.ReportAltarStrawSolder.newBuilder()
            .setIndex(102)
            .setType(22001)
            .build();

        playerStateHandler.handleReportAltarStrawSolder(1L, msg);

        verify(spawnSystem).reportAltarStrawSolder(1L, 102, 22001);
    }
}
