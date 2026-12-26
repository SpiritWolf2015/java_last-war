package com.gzc.just.play.last.war.sceneserver.connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.SceneNettyServer;
import com.gzc.just.play.last.war.sceneserver.process.GlobalActorCommandSink;

/**
 * 配置同步握手时序回归测试（对应 C++ AskRegiste → AskRegisteRet → AskAllCfgList）。
 */
@DisplayName("SceneCfgSyncService：配置同步握手")
class SceneCfgSyncServiceTest {

    @Test
    @DisplayName("CS 连接就绪后 SHALL 发送 AskRegiste(8194)")
    void sendsAskRegisteWhenCentralReady() throws Exception {
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        SceneNettyServer nettyServer = mock(SceneNettyServer.class);
        answerServerConfig(connectionManager, true);

        SceneCfgSyncService service = newService(connectionManager, nettyServer);
        invokeTryRegister(service);

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager).sendMsg(eq(ConnectionServerType.CENTRAL_SERVER),
            eq(SSToCS.MsgID.eMsgToCSFromSS_AskRegiste_VALUE), payload.capture());
        assertInstanceOf(SSToCS.AskRegiste.class, payload.getValue());
    }

    @Test
    @DisplayName("收到 AskRegisteRet(16386) 后 SHALL 只发一次 AskAllCfgList(8199)")
    void requestsAllCfgOnceAfterRegistered() {
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        SceneNettyServer nettyServer = mock(SceneNettyServer.class);

        SceneCfgSyncService service = newService(connectionManager, nettyServer);
        service.onServerMessageInOwnerThread(ConnectionServerType.CENTRAL_SERVER,
            CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet_VALUE, new byte[0], null);
        service.onServerMessageInOwnerThread(ConnectionServerType.CENTRAL_SERVER,
            CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet_VALUE, new byte[0], null);

        verify(connectionManager).sendMsg(eq(ConnectionServerType.CENTRAL_SERVER),
            eq(SSToCS.MsgID.eMsgToCSFromSS_AskAllCfgList_VALUE),
            org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("CS 未就绪时 SHALL NOT 发送 AskRegiste")
    void skipsWhenCentralNotReady() throws Exception {
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        SceneNettyServer nettyServer = mock(SceneNettyServer.class);
        answerServerConfig(connectionManager, false);

        SceneCfgSyncService service = newService(connectionManager, nettyServer);
        invokeTryRegister(service);

        verify(connectionManager, never()).sendMsg(
            eq(ConnectionServerType.CENTRAL_SERVER), anyInt(),
            org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("CS 下发的配置消息 SHALL 按 CS 发送方分发到 handler manager")
    void dispatchesCfgMessageWithCsPeer() {
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        SceneNettyServer nettyServer = mock(SceneNettyServer.class);
        com.gzc.just.play.last.war.common.handler.MessageHandlerManager handlerManager =
            mock(com.gzc.just.play.last.war.common.handler.MessageHandlerManager.class);
        when(nettyServer.getHandlerManager()).thenReturn(handlerManager);
        when(handlerManager.getHandler(eq(CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList_VALUE),
            org.mockito.ArgumentMatchers.any()))
            .thenReturn(mock(com.gzc.just.play.last.war.common.handler.SimpleMessageHandler.class));

        SceneCfgSyncService service = newService(connectionManager, nettyServer);
        assertTrue(service.owns(ConnectionServerType.CENTRAL_SERVER,
            CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList_VALUE), "SceneServer 拥有自己注册过的 CS 消息");
        service.onServerMessageInOwnerThread(ConnectionServerType.CENTRAL_SERVER,
            CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList_VALUE, new byte[]{1, 2}, null);

        ArgumentCaptor<com.gzc.just.play.last.war.common.annotation.MessagePeer> peer =
            ArgumentCaptor.forClass(com.gzc.just.play.last.war.common.annotation.MessagePeer.class);
        verify(handlerManager).processMessage(
            eq(CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList_VALUE),
            org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.isNull(),
            peer.capture());
        assertEquals(com.gzc.just.play.last.war.common.annotation.MessagePeer.CS, peer.getValue());
    }

    @Test
    @DisplayName("不属于 SceneServer 的消息 SHALL NOT 认领，由 GateServer 路由命中")
    void doesNotClaimMessagesWithoutHandler() {
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        SceneNettyServer nettyServer = mock(SceneNettyServer.class);
        com.gzc.just.play.last.war.common.handler.MessageHandlerManager handlerManager =
            mock(com.gzc.just.play.last.war.common.handler.MessageHandlerManager.class);
        when(nettyServer.getHandlerManager()).thenReturn(handlerManager);

        SceneCfgSyncService service = newService(connectionManager, nettyServer);
        // 24581 = CSToGS.OrderPostToGC（CS 下发给 Gate 的登录回包），SceneServer 无此 handler
        assertFalse(service.owns(ConnectionServerType.CENTRAL_SERVER, 24581),
            "未注册的消息 SHALL NOT 归 SceneServer，应由 GateServer 路由命中");
        verify(handlerManager, never()).processMessage(anyInt(), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    private static SceneCfgSyncService newService(ServerConnectionManager connectionManager,
        SceneNettyServer nettyServer) {
        SceneCfgSyncService service = new SceneCfgSyncService(connectionManager, nettyServer, 1,
            "127.0.0.1", 51001, "pwd");
        GlobalActorCommandSink sink = mock(GlobalActorCommandSink.class);
        doAnswer(inv -> {
            ((ProcessGlobalCommand) inv.getArgument(1)).execute();
            return true;
        }).when(sink).submit(org.mockito.ArgumentMatchers.eq(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS),
            org.mockito.ArgumentMatchers.any());
        service.setGlobalActor(sink);
        return service;
    }

    private static void answerServerConfig(ServerConnectionManager connectionManager, boolean ready) {
        doAnswer(inv -> {
            java.util.function.Consumer<Boolean> cb = inv.getArgument(1);
            cb.accept(ready);
            return null;
        }).when(connectionManager).queryServerConfig(eq(ConnectionServerType.CENTRAL_SERVER),
            org.mockito.ArgumentMatchers.any());
    }

    private static void invokeTryRegister(SceneCfgSyncService service) throws Exception {
        java.lang.reflect.Method method = SceneCfgSyncService.class.getDeclaredMethod("tryRegisterInOwnerThread");
        method.setAccessible(true);
        method.invoke(service);
    }
}
