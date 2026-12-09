package com.gzc.just.play.last.war.gateserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;

@DisplayName("GateServer：客户端断连上报 Scene")
class GateUserOfflineNotifyTest {

    @Test
    @DisplayName("断连应向 Scene 发送 GSToSS.UserOffLine(16388) 携带 nsid")
    void shouldNotifySceneUserOfflineOnDisconnect() {
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        GateNettyServer server = new GateNettyServer();
        server.configure(null, connectionManager);

        server.notifySceneUserOffline(1023L);

        ArgumentCaptor<Object> msgCaptor = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager).sendMsg(eq(ConnectionServerType.SCENE_SERVER),
            eq(GSToSS.MsgID.eMsgToSSFromGS_UserOffLine_VALUE), msgCaptor.capture());
        GSToSS.UserOffLine msg = (GSToSS.UserOffLine) msgCaptor.getValue();
        assertEquals(1023, msg.getUsernetid());
        assertEquals(GSToSS.MsgID.eMsgToSSFromGS_UserOffLine, msg.getMgsid());
    }
}
