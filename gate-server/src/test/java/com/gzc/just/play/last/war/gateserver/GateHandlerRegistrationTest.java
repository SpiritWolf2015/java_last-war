package com.gzc.just.play.last.war.gateserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.config.GateServerConfiguration;
import com.gzc.just.play.last.war.gateserver.handler.AskPingSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.CentralMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCFromSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCHandler;
import com.gzc.just.play.last.war.gateserver.handler.SceneMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.SimpleLoginHandler;

/**
 * GateServer 处理器注册 SHALL 走显式集合，SHALL NOT 回退到 Spring 容器按类型反查。
 */
@DisplayName("GateServer：显式集合处理器注册门禁")
class GateHandlerRegistrationTest {

    private static final List<Class<?>> GATE_HANDLERS = List.of(
        SimpleLoginHandler.class, OrderPostToGCHandler.class, OrderPostToGCFromSSHandler.class,
        AskPingSSHandler.class, CentralMessageForwarder.class, SceneMessageForwarder.class);

    @Test
    @DisplayName("GateNettyServer SHALL NOT 持有 ApplicationContext")
    void gateNettyServerDoesNotHoldApplicationContext() {
        for (Field field : GateNettyServer.class.getDeclaredFields()) {
            assertFalse(ApplicationContext.class.isAssignableFrom(field.getType()),
                "GateNettyServer must not hold ApplicationContext: " + field.getName());
        }
    }

    @Test
    @DisplayName("6 个 Gate handler SHALL 声明 @MessageHandler(GATE_SERVER) 且由显式清单注册")
    void gateHandlersAreDeclaredForExplicitRegistry() {
        Set<Class<?>> declared = Arrays.stream(GateServerConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        for (Class<?> handlerClass : GATE_HANDLERS) {
            MessageHandler annotation = handlerClass.getAnnotation(MessageHandler.class);
            assertNotNull(annotation, handlerClass.getSimpleName() + " SHALL 声明 @MessageHandler");
            assertTrue(Arrays.asList(annotation.serverTypes())
                .contains(ServerType.GATE_SERVER));
            assertTrue(declared.contains(handlerClass),
                handlerClass.getSimpleName() + " SHALL 由 GateServerConfiguration 显式清单注册");
        }
    }

    @Test
    @DisplayName("两个转发器 SHALL 声明非空的 @GcForward.msgIds")
    void gcForwardersDeclareMsgIds() {
        for (Class<?> forwarder : List.of(CentralMessageForwarder.class, SceneMessageForwarder.class)) {
            GcForward annotation = forwarder.getAnnotation(GcForward.class);
            assertNotNull(annotation, forwarder.getSimpleName() + " SHALL 声明 @GcForward");
            assertTrue(annotation.msgIds().length > 0);
        }
    }

    @Test
    @DisplayName("显式集合经 MessageHandlerScanner 注册到框架，无需容器反查")
    void explicitRegistryRegistersHandlers() {
        MessageHandlerRegistry registry = new MessageHandlerRegistry(List.of(new StubGateHandler()));
        MessageHandlerScanner scanner = new MessageHandlerScanner(registry);
        VirtualThreadServerFramework framework = new VirtualThreadServerFramework(
            FrameworkServerType.GATE_SERVER,
            new MessageDeserializerScanner(List.of()));

        scanner.registerHandlersForServerType(FrameworkServerType.GATE_SERVER, framework);

        assertEquals(1, framework.getHandlerManager().getHandlerCount());
    }

    @MessageHandler(name = "StubGateHandler", serverTypes = ServerType.GATE_SERVER,
        peer = MessagePeer.GC)
    static class StubGateHandler implements SimpleMessageHandler {

        private static final Logger LOGGER = LoggerFactory.getLogger(StubGateHandler.class);

        @Override
        public void handle(Object message, ChannelHandlerContext ctx) {
        }

        @Override
        public int getMessageId() {
            return 990001;
        }

        @Override
        public String getName() {
            return "StubGateHandler";
        }

        @Override
        public Logger getLogger() {
            return LOGGER;
        }

        @Override
        public MessagePeer getMessagePeer() {
            return MessagePeer.GC;
        }
    }
}
