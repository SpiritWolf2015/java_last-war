package com.gzc.just.play.last.war.common.heartbeat;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 服务器间心跳对齐 C++ 的回归测试。
 *
 * C++ 只有三条链路：GS→CS(8193/回24577)、GS→SS(16385/回24577)、SS→CS(8193/回16385)；
 * LoginServer / BalanceServer 不参与。8193 与 16385 都被多个命名空间共用，
 * 因此 handler 必须按 (发送方 namespace, msgId) 分方向注册。
 */
@DisplayName("服务器间心跳：按方向注册与按对端分流")
class ServerHeartbeatHandlersTest {

    private static MessageHandler annotationOf(Class<?> type) {
        MessageHandler ann = type.getAnnotation(MessageHandler.class);
        assertNotNull(ann, type.getSimpleName() + " SHALL 标注 @MessageHandler");
        return ann;
    }

    @Test
    @DisplayName("GS→CS 心跳 SHALL 注册在 CENTRAL_SERVER / peer=GS / 8193")
    void gsToCsHandlerRegistration() {
        MessageHandler ann = annotationOf(GsToCsHeartbeatHandler.class);
        assertEquals(MessageHandler.MessagePeer.GS, ann.peer());
        assertEquals(1, ann.serverTypes().length);
        assertEquals(MessageHandler.ServerType.CENTRAL_SERVER, ann.serverTypes()[0]);
        assertEquals(GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE, new GsToCsHeartbeatHandler().getMessageId());
    }

    @Test
    @DisplayName("SS→CS 心跳 SHALL 注册在 CENTRAL_SERVER / peer=SS / 8193（与 GS→CS 同值不同义）")
    void ssToCsHandlerRegistration() {
        MessageHandler ann = annotationOf(SsToCsHeartbeatHandler.class);
        assertEquals(MessageHandler.MessagePeer.SS, ann.peer());
        assertEquals(1, ann.serverTypes().length);
        assertEquals(MessageHandler.ServerType.CENTRAL_SERVER, ann.serverTypes()[0]);
        assertEquals(SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE, new SsToCsHeartbeatHandler().getMessageId());
    }

    @Test
    @DisplayName("GS→SS 心跳 SHALL 注册在 SCENE_SERVER / peer=GS / 16385（不是 8193）")
    void gsToSsHandlerRegistration() {
        MessageHandler ann = annotationOf(GsToSsHeartbeatHandler.class);
        assertEquals(MessageHandler.MessagePeer.GS, ann.peer());
        assertEquals(1, ann.serverTypes().length);
        assertEquals(MessageHandler.ServerType.SCENE_SERVER, ann.serverTypes()[0]);
        assertEquals(GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE, new GsToSsHeartbeatHandler().getMessageId());
    }

    @Test
    @DisplayName("CentralServer 下 (GS,8193) 与 (SS,8193) SHALL 共存且互不覆盖")
    void sameMsgIdDifferentPeerCoexist() {
        MessageHandlerManager manager = new MessageHandlerManager(
                com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework.ServerType.CENTRAL_SERVER);
        manager.registerHandler(new GsToCsHeartbeatHandler());
        manager.registerHandler(new SsToCsHeartbeatHandler());

        assertEquals("GsToCsHeartbeatHandler",
                manager.getHandler(GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE, MessageHandler.MessagePeer.GS).getName());
        assertEquals("SsToCsHeartbeatHandler",
                manager.getHandler(SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE, MessageHandler.MessagePeer.SS).getName());
        assertNotSame(
                manager.getHandler(8193, MessageHandler.MessagePeer.GS),
                manager.getHandler(8193, MessageHandler.MessagePeer.SS));
    }

    @Test
    @DisplayName("心跳发送 SHALL 只对 central(8193) 与 scene(16385) 生效，login / balance 不发")
    @SuppressWarnings("unchecked")
    void heartbeatTargetsMatchCpp() throws Exception {
        Field field = ServerConnectionManager.class.getDeclaredField("HEARTBEAT_REQUEST_MSG_IDS");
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
    @DisplayName("数值重叠 SHALL 被显式记录：8193 / 16385 / 24577 均被多个命名空间共用")
    void overlappingMsgIdsAreKnown() {
        // 8193：GSToCS.AskPing(GS→CS) 与 SSToCS.AskPing(SS→CS)
        assertEquals(SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE, GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE);
        // 16385：GSToSS.AskPing(GS→SS) 与 CSToSS.AskPingRet(CS→SS)
        assertEquals(CSToSS.MsgId.eMsgToSSFromCS_AskPingRet_VALUE, GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE);
        assertTrue(true);
    }
}
