package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

@ExtendWith(MockitoExtension.class)
@DisplayName("Guide步骤消息驱动事件规则切换")
class VirtualThreadBattleMessageHandlerGuideStepTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleInfo battleInfo;

    @Mock
    private BattleSession battleSession;

    private VirtualThreadBattleMessageHandler handler;

    /** 批 7 迁出的玩家状态消息服务。 */
    private BattlePlayerStateMessageService playerStateHandler;

    @BeforeEach
    void setUp() {
        handler = new VirtualThreadBattleMessageHandler(null, null, null, null, null, null, null, null);
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "battleSession", battleSession);
        playerStateHandler = new BattlePlayerStateMessageService(battleService, battleSession);

        when(battleInfo.getBattleId()).thenReturn(101L);
        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);

        doAnswer(invocation -> {
            BattleCommand cmd = invocation.getArgument(0);
            cmd.execute(battleSession);
            return true;
        }).when(battleSession).submitCommand(any(BattleCommand.class));
    }

    @Test
    @DisplayName("GuideStep 消息应投递到 BattleSession guide facade")
    void shouldDelegateGuideStepCompToBattleSessionFacade() {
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

        verify(battleSession).handleGuideStepComp(eq(1L), argThat(x -> x != null
            && x.getInfoCount() == 2
            && x.getInfo(0).getDtype() == GCToSS.AskSSGuideStepComp.edotype.ebornhero
            && x.getInfo(0).getStepid() == 1001
            && x.getInfo(1).getDtype() == GCToSS.AskSSGuideStepComp.edotype.ecomptask
            && x.getInfo(1).getStepid() == 90018));
    }
}
