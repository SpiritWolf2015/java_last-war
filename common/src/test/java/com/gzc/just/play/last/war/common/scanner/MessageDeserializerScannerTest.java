package com.gzc.just.play.last.war.common.scanner;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

/**
 * 反序列化器显式集合注册表的构造、只读发布与启动期缺失校验回归。
 */
@DisplayName("MessageDeserializerScanner：显式集合注册表")
class MessageDeserializerScannerTest {

    private static final int MODULE_MSG_ID = 900001;

    private static final int GLOBAL_ONLY_MSG_ID = 900002;

    @MessageDeserializer(messageId = MODULE_MSG_ID, messageType = GSToCS.Asking.class,
        module = "test-module", name = "TestPingDeserializer")
    @MessageDeserializer(messageId = GLOBAL_ONLY_MSG_ID, messageType = GSToCS.Asking.class,
        module = "", name = "GlobalOnlyDeserializer")
    static class TestConfig implements DeserializerConfigSource {
    }

    @Test
    @DisplayName("构造期从显式集合生成索引，未登记的 msgId 返回 null")
    void explicitConfigsBuildRegistry() {
        MessageDeserializerScanner scanner = new MessageDeserializerScanner(List.of(new TestConfig()));

        assertNotNull(scanner.getDeserializer(MODULE_MSG_ID));
        assertNotNull(scanner.getDeserializer(MODULE_MSG_ID, "test-module"));
        assertNotNull(scanner.getDeserializer(GLOBAL_ONLY_MSG_ID));
        assertNull(scanner.getDeserializer(999999));
    }

    @Test
    @DisplayName("空集合可构造出空注册表，不依赖运行时容器")
    void emptyCollectionBuildsEmptyRegistry() {
        MessageDeserializerScanner scanner = new MessageDeserializerScanner(List.of());

        assertEquals(0, scanner.getAllDeserializers().size());
        assertEquals(0, scanner.getAllDeserializersByModule().size());
    }

    @Test
    @DisplayName("模块优先、未命中回退全局，保留原静态工厂取用语义")
    void moduleFallbackPrefersModuleThenGlobal() {
        MessageDeserializerScanner scanner = new MessageDeserializerScanner(List.of(new TestConfig()));

        assertSame(scanner.getDeserializer(MODULE_MSG_ID),
            scanner.getDeserializerWithModuleFallback(MODULE_MSG_ID, "test-module"));
        assertSame(scanner.getDeserializer(GLOBAL_ONLY_MSG_ID),
            scanner.getDeserializerWithModuleFallback(GLOBAL_ONLY_MSG_ID, "unknown-module"));
        assertNull(scanner.getDeserializerWithModuleFallback(999999, "test-module"));
    }

    @Test
    @DisplayName("对外返回的是副本，调用方修改不影响已发布的只读索引")
    void publishedMapsAreSnapshots() {
        MessageDeserializerScanner scanner = new MessageDeserializerScanner(List.of(new TestConfig()));

        var snapshot = scanner.getAllDeserializers();
        snapshot.clear();

        assertEquals(2, scanner.getAllDeserializers().size());
    }

    @Test
    @DisplayName("注册了 handler 却没有反序列化器时 SHALL 在启动阶段抛异常")
    void checkMissingDeserializersFailsFast() {
        MessageHandlerManager manager = newManager();
        manager.registerHandler(900123, MessageHandler.MessagePeer.GS, mockHandler("MissingOne"));
        MessageDeserializerScanner scanner = new MessageDeserializerScanner(List.of(new TestConfig()));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
            () -> manager.checkMissingDeserializers(scanner));
        assertTrue(thrown.getMessage().contains("Missing deserializers at startup"));
    }

    @Test
    @DisplayName("全部 handler 都有反序列化器时 SHALL NOT 抛异常")
    void checkMissingDeserializersPassesWhenCovered() {
        MessageHandlerManager manager = newManager();
        manager.registerHandler(MODULE_MSG_ID, MessageHandler.MessagePeer.GS, mockHandler("CoveredOne"));
        MessageDeserializerScanner scanner = new MessageDeserializerScanner(List.of(new TestConfig()));

        assertDoesNotThrow(() -> manager.checkMissingDeserializers(scanner));
    }

    @Test
    @DisplayName("注册表缺失时 SHALL 显式失败，SHALL NOT 静默跳过校验")
    void checkMissingDeserializersRejectsNullScanner() {
        MessageHandlerManager manager = newManager();

        assertThrows(IllegalStateException.class, () -> manager.checkMissingDeserializers(null));
    }

    private static MessageHandlerManager newManager() {
        return new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
    }

    private static SimpleMessageHandler mockHandler(String name) {
        SimpleMessageHandler handler = mock(SimpleMessageHandler.class);
        when(handler.getName()).thenReturn(name);
        return handler;
    }
}
