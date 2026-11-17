package com.gzc.just.play.last.war.common.heartbeat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.connection.ServerToServerMessageDecoder;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 服务器间心跳对齐 C++ 的回归测试（common 侧：发送侧心跳表与角色回包口径）。
 *
 * C++ 只有三条链路：GS→CS(8193/回24577)、GS→SS(16385/回24577)、SS→CS(8193/回16385)；
 * LoginServer / BalanceServer 不参与。8193 与 16385 都被多个命名空间共用，
 * 因此 handler 必须按 (发送方 namespace, msgId) 分方向注册。
 *
 * 三个入站 handler 的注册断言已随 handler 归服移到 central-server / scene-server 模块，
 * 本文件只保留被测类位于 common 的用例。
 */
@DisplayName("服务器间心跳：发送侧按对端分流与角色回包")
class ServerHeartbeatHandlersTest {

    @Test
    @DisplayName("Gate 角色心跳 SHALL 只对 central(8193) 与 scene(16385) 生效，login / balance 不发")
    @SuppressWarnings("unchecked")
    void gateHeartbeatTargetsMatchCpp() throws Exception {
        Field field = ServerConnectionManager.class.getDeclaredField("GATE_HEARTBEAT_REQUEST_MSG_IDS");
        field.setAccessible(true);
        Map<ServerConnectionManager.ServerType, Integer> ids =
            (Map<ServerConnectionManager.ServerType, Integer>) field.get(null);

        assertEquals(GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE,
            ids.get(ServerConnectionManager.ServerType.CENTRAL_SERVER));
        assertEquals(GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE,
            ids.get(ServerConnectionManager.ServerType.SCENE_SERVER));
        assertFalse(ids.containsKey(ServerConnectionManager.ServerType.LOGIN_SERVER), "login 不发心跳");
        assertFalse(ids.containsKey(ServerConnectionManager.ServerType.BALANCE_SERVER), "balance 不发心跳");
        assertNull(ids.get(ServerConnectionManager.ServerType.LOGIN_SERVER));
    }

    @Test
    @DisplayName("Scene 角色心跳 SHALL 只发往 central：SSToCS.AskPing(8193)，回包 CSToSS.PingRet(16385)")
    @SuppressWarnings("unchecked")
    void sceneHeartbeatTargetsMatchCpp() throws Exception {
        Field field = ServerConnectionManager.class.getDeclaredField("SCENE_HEARTBEAT_REQUEST_MSG_IDS");
        field.setAccessible(true);
        Map<ServerConnectionManager.ServerType, Integer> ids =
            (Map<ServerConnectionManager.ServerType, Integer>) field.get(null);

        assertEquals(SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE,
            ids.get(ServerConnectionManager.ServerType.CENTRAL_SERVER));
        assertEquals(1, ids.size(), "scene 只 ping central");
        assertFalse(ids.containsKey(ServerConnectionManager.ServerType.SCENE_SERVER), "scene 不 ping 自己这类对端");
    }

    @Test
    @DisplayName("回包 msgId SHALL 按角色区分：scene←central 是 16385，其余是 24577")
    void heartbeatResponseIdByRole() throws Exception {
        ServerConnectionManager scene = new ServerConnectionManager("scene", null);
        ServerConnectionManager gate = new ServerConnectionManager("gate", null);
        ServerConnectionManager central = new ServerConnectionManager("central", null);
        try {
            java.lang.reflect.Method m = ServerConnectionManager.class
                .getDeclaredMethod("heartbeatResponseMsgId", ServerConnectionManager.ServerType.class);
            m.setAccessible(true);
            assertEquals(CSToSS.MsgId.eMsgToSSFromCS_AskPingRet_VALUE,
                m.invoke(scene, ServerConnectionManager.ServerType.CENTRAL_SERVER), "scene←central = PingRet 16385");
            assertEquals(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE,
                m.invoke(gate, ServerConnectionManager.ServerType.CENTRAL_SERVER), "gate←central = 24577");
            assertEquals(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE,
                m.invoke(gate, ServerConnectionManager.ServerType.SCENE_SERVER), "gate←scene = 24577");
        } finally {
            scene.shutdown();
            gate.shutdown();
            central.shutdown();
        }
    }

    @Test
    @DisplayName("角色心跳表 SHALL 按 roleName 选取：central 角色不主动发心跳")
    void heartbeatTableByRole() throws Exception {
        ServerConnectionManager scene = new ServerConnectionManager("scene", null);
        ServerConnectionManager central = new ServerConnectionManager("central", null);
        try {
            java.lang.reflect.Method m = ServerConnectionManager.class.getDeclaredMethod("heartbeatRequestMsgIds");
            m.setAccessible(true);
            Map<?, ?> sceneTable = (Map<?, ?>) m.invoke(scene);
            Map<?, ?> centralTable = (Map<?, ?>) m.invoke(central);
            assertTrue(sceneTable.containsKey(ServerConnectionManager.ServerType.CENTRAL_SERVER));
            assertTrue(centralTable.isEmpty(), "C++ 中 CentralServer 不主动发起心跳");
        } finally {
            scene.shutdown();
            central.shutdown();
        }
    }

    @Test
    @DisplayName("数值重叠 SHALL 被显式记录：8193 / 16385 / 24577 均被多个命名空间共用")
    void overlappingMsgIdsAreKnown() {
        // 8193：GSToCS.AskPing(GS→CS) 与 SSToCS.AskPing(SS→CS)
        assertEquals(SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE, GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE);
        // 16385：GSToSS.AskPing(GS→SS) 与 CSToSS.AskPingRet(CS→SS)
        assertEquals(CSToSS.MsgId.eMsgToSSFromCS_AskPingRet_VALUE, GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE);
        assertTrue(true);
    }

    @Test
    @DisplayName("Scenario 3.2：兜底 8193 应答 time SHALL 回显请求 time")
    void scenario3_2_fallbackPongEchoesRequestTime() throws Exception {
        long requestTime = 1357924680L;
        byte[] data = GSToCS.Asking.newBuilder().setTime(requestTime).build().toByteArray();

        AtomicReference<Object> written = new AtomicReference<>();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(mock(Channel.class));
        when(ctx.writeAndFlush(any())).thenAnswer(invocation -> {
            written.set(invocation.getArgument(0));
            return null;
        });

        ServerConnectionManager manager = new ServerConnectionManager("central", null);
        try {
            Method method = ServerConnectionManager.class.getDeclaredMethod(
                "handleHeartbeatRequest", ChannelHandlerContext.class, byte[].class);
            method.setAccessible(true);
            method.invoke(manager, ctx, data);

            Object out = written.get();
            assertNotNull(out, "SHALL 写出兜底心跳回包");
            ServerToServerMessageDecoder.ServerMessage message =
                (ServerToServerMessageDecoder.ServerMessage) out;
            assertEquals(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE, message.getMessageId());
            CSToGS.AskPing pong = CSToGS.AskPing.parseFrom(message.getData());
            assertEquals(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet, pong.getMgsid());
            assertEquals(requestTime, pong.getTime(), "兜底应答 time SHALL 回显请求 time");
        } finally {
            manager.shutdown();
        }
    }
}
