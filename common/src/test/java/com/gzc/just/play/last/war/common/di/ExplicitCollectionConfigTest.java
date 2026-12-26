package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.heartbeat.ServerHeartbeatDeserializerConfig;
import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;
import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;

/**
 * 8.2b-2a 静态门禁：两处集合来源 SHALL 收敛到唯一显式装配点，且装配链路仍可用。
 *
 * <p>去 Spring Boot 第 6 批：装配改由 {@link ExplicitCollectionConfig} 显式工厂方法驱动，
 * SHALL NOT 再依赖任何 Spring 容器。
 */
@DisplayName("8.2b-2a：显式集合唯一装配点门禁（零 Spring）")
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
    @DisplayName("显式集合 SHALL 不可变且实现进程级 ProcessPojo 契约")
    void explicitCollectionsShallBeImmutableProcessPojos() {
        ExplicitHandlerCollection handlers = new ExplicitHandlerCollection(List.of(new StubHandler()));
        ExplicitDeserializerConfigCollection configs =
            new ExplicitDeserializerConfigCollection(List.of(new StubConfig()));
        assertEquals(1, handlers.getHandlers().size());
        assertEquals(1, configs.getConfigs().size());
        assertThrows(UnsupportedOperationException.class, () -> handlers.getHandlers().add(new StubHandler()));
        assertThrows(UnsupportedOperationException.class, () -> configs.getConfigs().add(new StubConfig()));
        assertTrue(ProcessPojo.class.isAssignableFrom(ExplicitHandlerCollection.class));
        assertTrue(ProcessPojo.class.isAssignableFrom(ExplicitDeserializerConfigCollection.class));
    }

    @Test
    @DisplayName("经唯一装配点显式工厂构造后 registry / scanner SHALL 可用且分组语义不变")
    void assembledRegistriesShallWork() {
        ExplicitCollectionConfig factory = new ExplicitCollectionConfig();
        ExplicitHandlerCollection handlers =
            factory.explicitHandlerCollection(List.of(new StubContribution()));
        ExplicitDeserializerConfigCollection configs =
            factory.explicitDeserializerConfigCollection(List.of(new StubConfigContribution()));
        MessageHandlerRegistry registry = factory.messageHandlerRegistry(handlers);
        assertNotNull(registry);
        assertEquals(1, registry.registeredCounts().get(ServerType.BALANCE_SERVER));
        assertNotNull(factory.messageDeserializerScanner(configs));
        assertNotNull(factory.messageHandlerScanner(registry));
        assertEquals(1, handlers.getHandlers().size());
        assertEquals(1, configs.getConfigs().size());
    }

    @Test
    @DisplayName("装配点 SHALL 只按 contribution 聚合")
    void assemblyShallOnlyUseContributions() {
        ExplicitCollectionConfig factory = new ExplicitCollectionConfig();
        ExplicitHandlerCollection handlers =
            factory.explicitHandlerCollection(List.of(new StubContribution()));
        ExplicitDeserializerConfigCollection configs =
            factory.explicitDeserializerConfigCollection(List.of(new StubConfigContribution()));
        assertEquals(1, handlers.getHandlers().size());
        assertEquals(1, configs.getConfigs().size());
    }

    @Test
    @DisplayName("8.2d-2-4c：心跳 config SHALL 由 common 贡献点显式提供")
    void heartbeatConfigShallBeContributedExplicitly() {
        CommonDeserializerConfigContribution contribution = new CommonDeserializerConfigContribution();
        assertEquals(1, contribution.configs().size());
        assertTrue(contribution.configs().iterator().next() instanceof ServerHeartbeatDeserializerConfig);
        assertTrue(DeserializerConfigContribution.class.isAssignableFrom(CommonDeserializerConfigContribution.class));
        assertThrows(ClassNotFoundException.class, () -> Class.forName(
            "com.gzc.just.play.last.war.common.di.SpringDeserializerConfigContribution"));
    }
}
