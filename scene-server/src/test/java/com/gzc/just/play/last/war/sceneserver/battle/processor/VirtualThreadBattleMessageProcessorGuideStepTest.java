package com.gzc.just.play.last.war.sceneserver.battle.processor;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleProcessor GuideStep 路由")
class VirtualThreadBattleMessageProcessorGuideStepTest {

    @Mock
    private VirtualThreadBattleMessageHandler battleMessageHandler;
    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;
    @Mock
    private GateServerManager gateServerManager;

    @Test
    @DisplayName("AskGuideStepComp 应路由到 handler.handleGuideStepComp")
    void shouldRouteGuideStepCompToHandler() throws Exception {
        VirtualThreadBattleMessageProcessor processor = new VirtualThreadBattleMessageProcessor(
                battleMessageHandler,
                enhancedBattleSessionManager,
                gateServerManager
        );

        GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.newBuilder()
                .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                        .setDtype(GCToSS.AskSSGuideStepComp.edotype.ebornhero)
                        .setStepid(3101)
                        .build())
                .build();

        processor.process(1L,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE,
                msg.toByteArray(),
                null);

        verify(battleMessageHandler).handleGuideStepComp(eq(1L), argThat(x ->
                x != null
                        && x.getInfoCount() == 1
                        && x.getInfo(0).getDtype() == GCToSS.AskSSGuideStepComp.edotype.ebornhero
                        && x.getInfo(0).getStepid() == 3101));
    }
}
