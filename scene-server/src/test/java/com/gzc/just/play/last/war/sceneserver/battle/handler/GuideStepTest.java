package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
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
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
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
@DisplayName("Guide步骤消息驱动事件规则切换")
class GuideStepTest {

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
    @DisplayName("GuideStep 消息应投递到 BattleGuideEventService")
    void shouldDelegateGuideStepCompToGuideEventService() {
        when(battleInfo.getBattleType()).thenReturn(SceneBattleType.GUIDE1);
        when(capabilityBundle.supportsGuideBattleSpecialization()).thenReturn(true);

        GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.newBuilder()
            .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                .setDtype(GCToSS.AskSSGuideStepComp.edotype.ebornhero)
                .setStepid(1001)
                .build())
            .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                .setDtype(GCToSS.AskSSGuideStepComp.edotype.ecomptask)
                .setStepid(90018)
                .build())
            .build();

        playerStateHandler.handleGuideStepComp(1L, msg);

        verify(guideEventService).handleGuideStepComp(eq(1L), argThat(x -> x != null
            && x.getInfoCount() == 2
            && x.getInfo(0).getDtype() == GCToSS.AskSSGuideStepComp.edotype.ebornhero
            && x.getInfo(0).getStepid() == 1001
            && x.getInfo(1).getDtype() == GCToSS.AskSSGuideStepComp.edotype.ecomptask
            && x.getInfo(1).getStepid() == 90018));
    }
}
