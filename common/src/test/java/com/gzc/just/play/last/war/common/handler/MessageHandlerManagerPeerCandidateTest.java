package com.gzc.just.play.last.war.common.handler;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;

/**
 * 锁定入站连接按「有序发送方候选」查找 handler 的行为。
 *
 * 背景：SceneServer 的监听端口同时接 GateServer（GSToSS，GS 语义）与 CentralServer
 * （CSToSS，CS 语义），单一静态 peer 映射会让 CSToSS.CreateBattle(16500) 到达即被判为无 handler。
 */
@DisplayName("MessageHandlerManager：入站发送方候选查找")
class MessageHandlerManagerPeerCandidateTest {

    private static final List<MessageHandler.MessagePeer> SCENE_CANDIDATES =
            List.of(MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.CS);

    @Test
    @DisplayName("首选候选命中时 SHALL 不回退到后续候选")
    void preferredCandidateWins() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        StubHandler gsHandler = new StubHandler(16387, "SceneReportGCMsgHandler");
        StubHandler csHandler = new StubHandler(16387, "NotifyUserInfoHandler");
        manager.registerHandler(16387, MessageHandler.MessagePeer.GS, gsHandler);
        manager.registerHandler(16387, MessageHandler.MessagePeer.CS, csHandler);

        assertSame(gsHandler, manager.findHandler(16387, SCENE_CANDIDATES));
    }

    @Test
    @DisplayName("首选候选未注册时 SHALL 回退到 CS（CreateBattle 16500 场景）")
    void fallsBackToCsWhenPreferredMissing() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        StubHandler csHandler = new StubHandler(16500, "CreateBattleHandler");
        manager.registerHandler(16500, MessageHandler.MessagePeer.CS, csHandler);

        assertSame(csHandler, manager.findHandler(16500, SCENE_CANDIDATES));
    }

    @Test
    @DisplayName("所有候选都未注册时 SHALL 返回 null")
    void returnsNullWhenNoCandidateMatches() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);

        assertNull(manager.findHandler(16500, SCENE_CANDIDATES));
        assertNull(manager.findHandler(16500, null));
    }

    private static final class StubHandler implements SimpleMessageHandler {

        private static final Logger LOGGER = LoggerFactory.getLogger(StubHandler.class);

        private final int msgId;
        private final String name;

        private StubHandler(int msgId, String name) {
            this.msgId = msgId;
            this.name = name;
        }

        @Override
        public void handle(Object message, ChannelHandlerContext ctx) {
            // 测试用桩，不做任何处理
        }

        @Override
        public int getMessageId() {
            return msgId;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Logger getLogger() {
            return LOGGER;
        }
    }
}
