package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.annotation.MessageDeserializers;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * SceneServer 反序列化登记表回归。
 *
 * 启动时 `MessageHandlerManager.checkMissingDeserializers()` 会对"注册了 handler 却没有反序列化器"
 * 的 msgId 打 `[CONFIG ERROR]`。16417 / 16419 曾长期漏登记，全靠 handler 里的 `byte[]` 兜底分支
 * 侥幸可用——这里把登记表锁死，防止再次漏登记。
 */
@DisplayName("SceneServerDeserializerConfig：CSToSS 配置消息登记")
class SceneServerDeserializerRegistrationTest {

    private static List<MessageDeserializer> declared() {
        MessageDeserializers container = SceneServerDeserializerConfig.class.getAnnotation(MessageDeserializers.class);
        assertNotNull(container, "SceneServerDeserializerConfig SHALL 声明 @MessageDeserializer");
        return Arrays.asList(container.value());
    }

    private static MessageDeserializer find(int messageId) {
        return declared().stream()
                .filter(a -> a.messageId() == messageId)
                .findFirst()
                .orElse(null);
    }

    @Test
    @DisplayName("16417 / 16419 SHALL 已在 SceneServer 登记反序列化器")
    void robotAiCfgDeserializersRegistered() {
        MessageDeserializer aiCfg = find(CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAICfgList_VALUE);
        assertNotNull(aiCfg, "16417 NotifyRobotAICfgList SHALL 已登记");
        assertEquals(CSToSS.NotifyRobotAICfgList.class, aiCfg.messageType());
        assertEquals("scene-server", aiCfg.module());
        assertEquals("NotifyRobotAICfgListDeserializer", aiCfg.name());

        MessageDeserializer aiPath = find(CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAIPathCfgList_VALUE);
        assertNotNull(aiPath, "16419 NotifyRobotAIPathCfgList SHALL 已登记");
        assertEquals(CSToSS.NotifyRobotAIPathCfgList.class, aiPath.messageType());
        assertEquals("scene-server", aiPath.module());
        assertEquals("NotifyRobotAIPathCfgListDeserializer", aiPath.name());
    }

    @Test
    @DisplayName("登记表 SHALL NOT 出现重复 msgId（否则后登记者静默覆盖先登记者）")
    void noDuplicateMessageIds() {
        List<MessageDeserializer> all = declared();
        long distinct = all.stream().map(MessageDeserializer::messageId).distinct().count();
        assertEquals(all.size(), distinct, "反序列化登记表出现重复 msgId");
        assertTrue(all.stream().map(MessageDeserializer::name).distinct().count() == all.size(),
                "反序列化登记表出现重复 name");
    }
}
