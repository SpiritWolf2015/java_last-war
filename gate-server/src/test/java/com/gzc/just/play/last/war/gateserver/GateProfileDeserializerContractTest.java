package com.gzc.just.play.last.war.gateserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.config.GateServerDeserializerConfig;
import com.gzc.just.play.last.war.gateserver.handler.CentralMessageForwarder;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 改名 / 改头像消息的反序列化登记语义锁。
 *
 * <p>8286 与 8500 由 {@code CentralMessageForwarder.@GcForward} 转发到 CS，
 * Gate 侧必须同时登记 {@code @MessageDeserializer}，否则
 * {@code MessageHandlerManager.checkMissingDeserializers} 在启动时硬性失败。</p>
 */
@DisplayName("改名/改头像：GS 反序列化登记语义锁")
class GateProfileDeserializerContractTest {

    private static final int MSG_ID_CHANGE_NICK_NAME = 8286;

    private static final int MSG_ID_CHANGE_HEADER_ID = 8500;

    @Test
    @DisplayName("8286 SHALL 登记为 GCToCS.ChangeNickName 且模块为 gate-server")
    void changeNickNameShallBeRegistered() {
        assertDeserializer(MSG_ID_CHANGE_NICK_NAME, GCToCS.ChangeNickName.class, "ChangeNickNameDeserializer");
    }

    @Test
    @DisplayName("8500 SHALL 登记为 GCToCS.AskChangeheaderId 且模块为 gate-server")
    void changeHeaderIdShallBeRegistered() {
        assertDeserializer(MSG_ID_CHANGE_HEADER_ID, GCToCS.AskChangeheaderId.class, "AskChangeheaderIdDeserializer");
    }

    @Test
    @DisplayName("启动自检口径：scanner 按 gate-server 模块能查到两个反序列化器")
    void startupCheckShallFindBoth() {
        MessageDeserializerScanner scanner =
            new MessageDeserializerScanner(List.of(new GateServerDeserializerConfig()));
        assertNotNull(scanner.getDeserializer(MSG_ID_CHANGE_NICK_NAME, "gate-server"),
            "8286 SHALL 有反序列化器，否则 checkMissingDeserializers 启动失败");
        assertNotNull(scanner.getDeserializer(MSG_ID_CHANGE_HEADER_ID, "gate-server"),
            "8500 SHALL 有反序列化器，否则 checkMissingDeserializers 启动失败");
    }

    @Test
    @DisplayName("@GcForward 白名单 SHALL 恰含一次 8286 与一次 8500")
    void forwardWhitelistShallCoverBoth() {
        GcForward annotation = CentralMessageForwarder.class.getAnnotation(GcForward.class);
        assertNotNull(annotation, "CentralMessageForwarder SHALL 声明 @GcForward");
        assertEquals(1, countOf(annotation.msgIds(), MSG_ID_CHANGE_NICK_NAME));
        assertEquals(1, countOf(annotation.msgIds(), MSG_ID_CHANGE_HEADER_ID));
    }

    private static void assertDeserializer(int msgId, Class<?> messageType, String name) {
        boolean found = false;
        for (MessageDeserializer deserializer
            : GateServerDeserializerConfig.class.getAnnotationsByType(MessageDeserializer.class)) {
            if (deserializer.messageId() == msgId) {
                assertEquals(messageType, deserializer.messageType(), msgId + " 的消息类型 SHALL 与 CS 侧 parseFrom 一致");
                assertEquals("gate-server", deserializer.module(), msgId + " SHALL 登记在 gate-server 模块");
                assertEquals(name, deserializer.name(), msgId + " SHALL 沿用现有命名风格");
                found = true;
            }
        }
        assertTrue(found, msgId + " SHALL 有反序列化器，否则 checkMissingDeserializers 启动失败");
    }

    private static int countOf(int[] msgIds, int target) {
        int count = 0;
        for (int msgId : msgIds) {
            if (msgId == target) {
                count++;
            }
        }
        return count;
    }
}
