package com.gzc.just.play.last.war.sceneserver.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;

/**
 * 锁定 SceneServer 消息注册表的命名空间归属。
 *
 * 背景：msgId 16387 同时是 `GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg`（GS→SS）与
 * `GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir`（GC→SS）。两者共用一张按 msgId 单一索引的
 * 注册表，`AskMoveDirHandler` 后注册即静默覆盖了 `SceneReportGCMsgHandler`，
 * 导致全部 Gate→Scene 转发包被丢弃（日志每秒一条
 * `Unexpected message type for AskMoveDir`）。
 *
 * 本测试用断言把归属锁死，防止再次被覆盖。
 */
@DisplayName("SceneServer 消息注册表命名空间归属")
class SceneServerHandlerRegistryTest {

    @Test
    @DisplayName("16387 必须解析为 SceneReportGCMsgHandler")
    void reportGcMsgHandlerMustOwnMessageId16387() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        ReportGCMsgHandler reportHandler = new ReportGCMsgHandler();
        manager.registerHandler(reportHandler);

        assertEquals(GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg_VALUE, reportHandler.getMessageId());

        SimpleMessageHandler resolved = manager.getHandler(GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg_VALUE);
        assertNotNull(resolved, "16387 必须有注册者");
        assertEquals("SceneReportGCMsgHandler", resolved.getName(),
                "16387 必须归属 SceneReportGCMsgHandler，否则 Gate 转发链再次被抢占");
    }

    @Test
    @DisplayName("GC 直连时代的 AskMoveDirHandler / AskPingSSHandler 必须已被移除")
    void legacyDirectHandlersMustBeRemoved() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName(
                "com.gzc.just.play.last.war.sceneserver.handler.AskMoveDirHandler"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName(
                "com.gzc.just.play.last.war.sceneserver.handler.AskPingSSHandler"));
    }
}
