package com.gzc.just.play.last.war.common.handler;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 锁定消息注册表的冲突 fail-fast 行为。
 *
 * 背景：历史实现是 `handlers.put(messageId, handler)` 静默覆盖，后注册者无声胜出。
 * SceneServer 的 16387 因此被 `AskMoveDirHandler`（GC->SS 命名空间）抢走
 * `SceneReportGCMsgHandler`（GS->SS 命名空间）的位置，导致全部 Gate→Scene 转发包被丢弃，
 * 且只能靠翻启动日志的注册顺序才能定位。
 */
@DisplayName("消息 handler 注册冲突检测")
class MessageHandlerConflictTest {

    @Test
    @DisplayName("同一 msgId 被不同 handler 注册 SHALL 抛异常，且不得静默覆盖")
    void throwsWhenDifferentHandlerClaimsSameMsgId() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        FakeHandler first = new FakeHandler(16387, "FirstHandler");
        manager.registerHandler(first);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> manager.registerHandler(new FakeHandler(16387, "SecondHandler")));

        assertTrue(ex.getMessage().contains("FirstHandler"), "异常需指出原占用者");
        assertTrue(ex.getMessage().contains("SecondHandler"), "异常需指出新抢占者");
        assertSame(first, manager.getHandler(16387), "冲突时不得覆盖已注册的 handler");
    }

    @Test
    @DisplayName("异常消息 SHALL 含冲突双方的类名")
    void messageContainsBothClassNames() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        manager.registerHandler(new FakeHandler(16387, "FirstHandler"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> manager.registerHandler(new FakeHandler(16387, "SecondHandler")));

        assertTrue(ex.getMessage().contains(FakeHandler.class.getName()),
                "异常需含类名以便定位到具体实现类");
    }

    @Test
    @DisplayName("同一 handler 对同一 msgId 重复注册视为幂等，不报错")
    void allowsSameHandlerReRegistration() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        FakeHandler handler = new FakeHandler(16387, "GcForwarder");

        manager.registerHandler(handler);
        // @GcForward 转发器会以多个 msgId 注册自身，重复初始化不应误报
        assertDoesNotThrow(() -> manager.registerHandler(handler));
        assertDoesNotThrow(() -> manager.registerHandler(16387, handler));
        assertSame(handler, manager.getHandler(16387));
    }

    @Test
    @DisplayName("同一 handler 注册到不同 msgId SHALL 正常（@GcForward 场景）")
    void allowsSameHandlerAcrossDistinctMsgIds() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.GATE_SERVER);
        FakeHandler forwarder = new FakeHandler(16386, "SceneMessageForwarder");

        assertDoesNotThrow(() -> {
            manager.registerHandler(16386, forwarder);
            manager.registerHandler(16387, forwarder);
            manager.registerHandler(16388, forwarder);
        });
        assertEquals(3, manager.getHandlerCount());
    }

    private static final class FakeHandler implements SimpleMessageHandler {
        private static final Logger LOGGER = LoggerFactory.getLogger(FakeHandler.class);
        private final int msgId;
        private final String name;

        private FakeHandler(int msgId, String name) {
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
