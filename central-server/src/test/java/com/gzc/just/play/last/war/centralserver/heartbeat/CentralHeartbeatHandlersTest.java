package com.gzc.just.play.last.war.centralserver.heartbeat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.handler.GsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 中心服心跳入站处理器回归测试：GS→CS 与 SS→CS 同为 8193，靠 (peer, msgId) 分表共存。
 *
 * 由 {@code common/heartbeat/ServerHeartbeatHandlersTest} 拆分而来，随 handler 归服迁入本模块。
 */
@DisplayName("中心服心跳：按方向注册与同值共存")
class CentralHeartbeatHandlersTest {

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
    @DisplayName("CentralServer 下 (GS,8193) 与 (SS,8193) SHALL 共存且互不覆盖")
    void sameMsgIdDifferentPeerCoexist() {
        MessageHandlerManager manager = new MessageHandlerManager(
            VirtualThreadServerFramework.ServerType.CENTRAL_SERVER);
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
}
