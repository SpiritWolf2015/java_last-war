package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.heartbeat.ServerHeartbeatDeserializerConfig;
import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;
import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;

/**
 * 8.2b-2a 静态门禁：两处集合来源 SHALL 收敛到唯一显式装配点，且装配后的注册链路仍可用。
 */
@DisplayName("8.2b-2a：显式集合唯一装配点门禁")
class ExplicitCollectionConfigTest {

    /** 测试用处理器：只提供注册表分组所需的最小实现。 */
    @MessageHandler(name = "StubHandler", serverTypes = ServerType.BALANCE_SERVER)
    static class StubHandler implements SimpleMessageHandler {

        private static final Logger LOGGER = LoggerFactory.getLogger(StubHandler.class);

        @Override
        public void handle(Object message, ChannelHandlerContext ctx) {
            // 测试桩不处理消息
        }

        @Override
        public int getMessageId() {
            return 1;
        }

        @Override
        public String getName() {
            return "StubHandler";
        }

        @Override
        public Logger getLogger() {
            return LOGGER;
        }
    }

    /** 测试用反序列化配置来源。 */
    static class StubConfig implements DeserializerConfigSource {
    }

    /** 测试用图集合贡献点。 */
    static class StubContribution implements HandlerCollectionContribution {

        @Override
        public Set<SimpleMessageHandler> handlers() {
            return Set.of(new StubHandler());
        }
    }

    /** 测试用反序列化配置贡献点。 */
    static class StubConfigContribution implements DeserializerConfigContribution {

        @Override
        public Set<DeserializerConfigSource> configs() {
            return Set.of(new StubConfig());
        }
    }

    @Test
    @DisplayName("registry / scanner SHALL NOT 再带 @Component，来源收敛到唯一装配点")
    void registriesShallNotBeSpringComponents() {
        assertNull(MessageHandlerRegistry.class.getAnnotation(Component.class));
        assertNull(MessageDeserializerScanner.class.getAnnotation(Component.class));
        assertNull(MessageHandlerScanner.class.getAnnotation(Component.class));
        assertEquals(5, Arrays.stream(ExplicitCollectionConfig.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .count(), "装配点 SHALL 恰好 5 个 @Bean");
    }

    @Test
    @DisplayName("显式集合 SHALL 不可变且实现进程级 ProcessPojo 契约")
    void explicitCollectionsShallBeImmutableProcessPojos() {
        ExplicitHandlerCollection handlers = new ExplicitHandlerCollection(List.of(new StubHandler()));
        ExplicitDeserializerConfigCollection configs =
            new ExplicitDeserializerConfigCollection(List.of(new StubConfig()));
        assertEquals(1, handlers.handlers().size());
        assertEquals(1, configs.configs().size());
        assertThrows(UnsupportedOperationException.class, () -> handlers.handlers().add(new StubHandler()));
        assertThrows(UnsupportedOperationException.class, () -> configs.configs().add(new StubConfig()));
        assertTrue(ProcessPojo.class.isAssignableFrom(ExplicitHandlerCollection.class));
        assertTrue(ProcessPojo.class.isAssignableFrom(ExplicitDeserializerConfigCollection.class));
    }

    @Test
    @DisplayName("经唯一装配点构造后 registry / scanner SHALL 可用且分组语义不变")
    void assembledRegistriesShallWork() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(StubHandler.class, StubHandler::new);
            ctx.registerBean(StubConfig.class, StubConfig::new);
            ctx.registerBean(StubContribution.class, StubContribution::new);
            ctx.registerBean(StubConfigContribution.class, StubConfigContribution::new);
            ctx.register(ExplicitCollectionConfig.class);
            ctx.refresh();

            MessageHandlerRegistry registry = ctx.getBean(MessageHandlerRegistry.class);
            assertNotNull(registry);
            assertEquals(1, registry.registeredCounts().get(ServerType.BALANCE_SERVER));
            assertNotNull(ctx.getBean(MessageHandlerScanner.class));
            assertNotNull(ctx.getBean(MessageDeserializerScanner.class));
            assertEquals(1, ctx.getBean(ExplicitHandlerCollection.class).handlers().size());
            assertEquals(1, ctx.getBean(ExplicitDeserializerConfigCollection.class).configs().size());
        }
    }

    @Test
    @DisplayName("装配点 SHALL 只按 contribution 聚合，SHALL NOT 回退到容器按类型扫描")
    void assemblyShallOnlyUseContributions() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean(StubHandler.class, StubHandler::new);
            ctx.registerBean(StubConfig.class, StubConfig::new);
            ctx.registerBean(StubContribution.class, StubContribution::new);
            ctx.registerBean(StubConfigContribution.class, StubConfigContribution::new);
            ctx.register(ExplicitCollectionConfig.class);
            ctx.refresh();
            assertEquals(1, ctx.getBean(ExplicitHandlerCollection.class).handlers().size());
            assertEquals(1, ctx.getBean(ExplicitDeserializerConfigCollection.class).configs().size());
        }
    }

    @Test
    @DisplayName("8.2d-2-4c：心跳 config 清 @Component 后 SHALL 由 common 贡献点显式提供")
    void heartbeatConfigShallBeContributedExplicitly() {
        assertNull(ServerHeartbeatDeserializerConfig.class.getAnnotation(Component.class));
        CommonDeserializerConfigContribution contribution = new CommonDeserializerConfigContribution();
        assertEquals(1, contribution.configs().size());
        assertTrue(contribution.configs().iterator().next() instanceof ServerHeartbeatDeserializerConfig);
        assertTrue(DeserializerConfigContribution.class.isAssignableFrom(CommonDeserializerConfigContribution.class));
        assertThrows(ClassNotFoundException.class, () -> Class.forName(
            "com.gzc.just.play.last.war.common.di.SpringDeserializerConfigContribution"));
    }
}
