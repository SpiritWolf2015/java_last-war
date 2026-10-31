package com.gzc.just.play.last.war.common.handler;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;

/**
 * 锁定 `@MessageHandler(peer = ...)` 注解到注册表发送方的桥接。
 *
 * 注解只是元数据，不会自动改变 `SimpleMessageHandler.getMessagePeer()` 的返回值。
 * 若注册时不读取注解，所有 handler 都会落到默认发送方，按发送方分表形同虚设——
 * 曾导致 LoginServer 的登录请求找不到 handler（注册到 GS，而入站按 GC 查表）。
 */
@DisplayName("peer 注解桥接")
class MessagePeerAnnotationTest {

    @Test
    @DisplayName("注解声明的发送方 SHALL 决定 handler 注册到哪个发送方")
    void annotationPeerIsHonouredOnRegister() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.LOGIN_SERVER);
        AnnotatedHandler handler = new AnnotatedHandler();

        manager.registerHandler(handler);

        assertSame(handler, manager.getHandler(40961, MessageHandler.MessagePeer.GC),
                "注解声明 peer=GC，应注册到 GC 下（LoginServer 入站即按 GC 查表）");
        assertNull(manager.getHandler(40961, MessageHandler.MessagePeer.GS),
                "不应落到默认发送方 GS");
    }

    @Test
    @DisplayName("无注解时 SHALL 回退到 getMessagePeer()")
    void fallsBackToInterfaceMethodWhenNoAnnotation() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        UnannotatedHandler handler = new UnannotatedHandler();

        manager.registerHandler(handler);

        assertSame(handler, manager.getHandler(16387, MessageHandler.MessagePeer.CS));
    }

    @MessageHandler(serverTypes = MessageHandler.ServerType.LOGIN_SERVER,
                    peer = MessageHandler.MessagePeer.GC)
    private static final class AnnotatedHandler implements SimpleMessageHandler {
        private static final Logger LOGGER = LoggerFactory.getLogger(AnnotatedHandler.class);

        @Override
        public void handle(Object message, ChannelHandlerContext ctx) {
            // 测试用桩
        }

        @Override
        public int getMessageId() {
            return 40961;
        }

        @Override
        public String getName() {
            return "AnnotatedHandler";
        }

        @Override
        public Logger getLogger() {
            return LOGGER;
        }
    }

    private static final class UnannotatedHandler implements SimpleMessageHandler {
        private static final Logger LOGGER = LoggerFactory.getLogger(UnannotatedHandler.class);

        @Override
        public void handle(Object message, ChannelHandlerContext ctx) {
            // 测试用桩
        }

        @Override
        public int getMessageId() {
            return 16387;
        }

        @Override
        public MessageHandler.MessagePeer getMessagePeer() {
            return MessageHandler.MessagePeer.CS;
        }

        @Override
        public String getName() {
            return "UnannotatedHandler";
        }

        @Override
        public Logger getLogger() {
            return LOGGER;
        }
    }
}
