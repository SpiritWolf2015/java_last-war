package com.gzc.just.play.last.war.gateserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.config.GateServerDeserializerConfig;
import com.gzc.just.play.last.war.gateserver.handler.CentralMessageForwarder;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 引导战建战请求 8240 SHALL 经 GS 转发到 CS 的语义锁（Scenario S1）。
 *
 * <p>8240 是 GC 消息，GateServer 用 {@code GSToCS.ReportGCMsg}(8195) 的
 * {@code othermsgid} 包装转发；本测试锁定 GS 侧转发白名单与反序列化器两处前置，
 * 任何一处缺失都会让请求在到达 CentralServer 之前被丢弃或触发启动自检失败。</p>
 */
@DisplayName("引导战入口：GS 转发链路语义锁（S1）")
class GuideBattleForwardingContractTest {

    private static final int MSG_ID_ASK_GUIDE_BATTLE = 8240;

    @Test
    @DisplayName("S1 CentralMessageForwarder.@GcForward SHALL 恰含一次 8240")
    void s1_gsForwardingShallCover8240() {
        GcForward annotation = CentralMessageForwarder.class.getAnnotation(GcForward.class);
        assertNotNull(annotation, "CentralMessageForwarder SHALL 声明 @GcForward");
        int occurrences = 0;
        for (int msgId : annotation.msgIds()) {
            if (msgId == MSG_ID_ASK_GUIDE_BATTLE) {
                occurrences++;
            }
        }
        assertEquals(1, occurrences, "@GcForward.msgIds SHALL 恰含一次 8240（A5 路由唯一归属）");
    }

    @Test
    @DisplayName("S1 GateServerDeserializerConfig SHALL 登记 AskCSCreateGuideBattle 反序列化器")
    void s1_deserializerShallCover8240() {
        boolean found = false;
        for (MessageDeserializer deserializer
            : GateServerDeserializerConfig.class.getAnnotationsByType(MessageDeserializer.class)) {
            if (deserializer.messageId() == MSG_ID_ASK_GUIDE_BATTLE) {
                assertEquals(GCToCS.AskCSCreateGuideBattle.class, deserializer.messageType(),
                    "8240 反序列化器 SHALL 解析 AskCSCreateGuideBattle");
                assertEquals("gate-server", deserializer.module(),
                    "8240 反序列化器 SHALL 登记在 gate-server 模块");
                found = true;
            }
        }
        assertTrue(found, "8240 SHALL 有反序列化器，否则 checkMissingDeserializers 启动失败");
    }
}
