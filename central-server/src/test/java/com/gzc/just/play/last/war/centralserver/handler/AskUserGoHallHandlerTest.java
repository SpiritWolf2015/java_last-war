package com.gzc.just.play.last.war.centralserver.handler;

import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.answerTrySendMsg;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.service.AskUserGoHallService;
import com.gzc.just.play.last.war.centralserver.service.GuideProgressConsts;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 8226 消费侧回归（Scenario S31 / S32）：捕获 24581 下发的双 BattleStateChange。
 */
@DisplayName("AskUserGoHallHandler：8226 消费侧双状态下发（S31/S32）")
class AskUserGoHallHandlerTest {

    private static final long USER_ID = 10001L;

    private static final int NSID = 1001;

    private UserStatusService userStatusService;

    private ServerConnectionManager connectionManager;

    private AskUserGoHallHandler handler;

    @BeforeEach
    void setUp() {
        userStatusService = mock(UserStatusService.class);
        when(userStatusService.resolveNsidByUserId(USER_ID)).thenReturn(NSID);
        when(userStatusService.resolveNsidByUserId(99999L)).thenReturn(null);
        connectionManager = mock(ServerConnectionManager.class);
        answerTrySendMsg(connectionManager, true);
        CentralServerConnector connector = mock(CentralServerConnector.class);
        when(connector.getConnectionManager()).thenReturn(connectionManager);
        AskUserGoHallService service = new AskUserGoHallService();
        service.configure(userStatusService, connector);
        handler = new AskUserGoHallHandler();
        handler.configure(service, (route, command) -> command.run());
    }

    @Test
    @DisplayName("S31 有效 guid SHALL 依次下发 finish=5 与 waiting=1 且无第三条")
    void s31_validGuidShallSendFinishThenWaiting() throws Exception {
        handler.handle(SSToCS.AskUserGoHall.newBuilder().setGuid(USER_ID).build(), null);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager, times(2))
            .trySendMsg(eq(ConnectionServerType.GATE_SERVER),
                eq(GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC), captor.capture(), any());
        CSToGS.OrderPostToGC first = (CSToGS.OrderPostToGC) captor.getAllValues().get(0);
        CSToGS.OrderPostToGC second = (CSToGS.OrderPostToGC) captor.getAllValues().get(1);
        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE, first.getOthermsgid());
        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE, second.getOthermsgid());
        assertEquals(NSID, first.getUsernetinfo(0).getGcnid());
        assertEquals(GuideProgressConsts.BATTLE_STATE_FINISH_VALUE,
            GSToGC.BattleStateChange.parseFrom(first.getOthermsg()).getState());
        assertEquals(GuideProgressConsts.BATTLE_STATE_WAITING_VALUE,
            GSToGC.BattleStateChange.parseFrom(second.getOthermsg()).getState());
        assertEquals(5, GuideProgressConsts.BATTLE_STATE_FINISH_VALUE);
        assertEquals(1, GuideProgressConsts.BATTLE_STATE_WAITING_VALUE);
    }

    @Test
    @DisplayName("S32 非法 guid SHALL 静默跳过且零下发")
    void s32_invalidGuidShallSkipSilently() throws Exception {
        handler.handle(SSToCS.AskUserGoHall.newBuilder().build(), null);
        handler.handle(SSToCS.AskUserGoHall.newBuilder().setGuid(0L).build(), null);
        handler.handle(SSToCS.AskUserGoHall.newBuilder().setGuid(99999L).build(), null);
        handler.handle("unexpected", null);

        verify(connectionManager, never())
            .trySendMsg(eq(ConnectionServerType.GATE_SERVER), anyInt(), any(), any());
    }
}
