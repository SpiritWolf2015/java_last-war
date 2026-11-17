package com.gzc.just.play.last.war.sceneserver.heartbeat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.sceneserver.handler.GsToSsHeartbeatHandler;

/**
 * 场景服心跳入站处理器回归测试：GS→SS 用 16385，不是 8193。
 *
 * 由 {@code common/heartbeat/ServerHeartbeatHandlersTest} 拆分而来，随 handler 归服迁入本模块。
 */
@DisplayName("场景服心跳：GS→SS 按方向注册")
class SceneHeartbeatHandlersTest {

    @Test
    @DisplayName("GS→SS 心跳 SHALL 注册在 SCENE_SERVER / peer=GS / 16385（不是 8193）")
    void gsToSsHandlerRegistration() {
        MessageHandler ann = GsToSsHeartbeatHandler.class.getAnnotation(MessageHandler.class);
        assertNotNull(ann, "GsToSsHeartbeatHandler SHALL 标注 @MessageHandler");
        assertEquals(MessageHandler.MessagePeer.GS, ann.peer());
        assertEquals(1, ann.serverTypes().length);
        assertEquals(MessageHandler.ServerType.SCENE_SERVER, ann.serverTypes()[0]);
        assertEquals(GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE, new GsToSsHeartbeatHandler().getMessageId());
    }
}
