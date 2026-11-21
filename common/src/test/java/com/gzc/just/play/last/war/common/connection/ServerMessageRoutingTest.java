package com.gzc.just.play.last.war.common.connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 服务器间消息路由：按 (发送方 namespace, msgId) 归属投递，而不是按注册顺序抢。
 *
 * all-in-one 下多个服务器共用一个 ServerConnectionManager、共用一条到 CentralServer 的连接，
 * CSToGS（Gate 的消息）与 CSToSS（Scene 的消息）会走同一条连接抵达，
 * 必须先判定归属、再投递，且归属必须唯一。
 */
@DisplayName("ServerConnectionManager：服务器间消息归属路由")
class ServerMessageRoutingTest {

    private ServerConnectionManager manager;

    @BeforeEach
    void setUp() {
        manager = new ServerConnectionManager();
    }

    @AfterEach
    void tearDown() {
        manager.shutdown();
    }

    @Test
    @DisplayName("唯一归属者 SHALL 收到消息，其他服务器 SHALL NOT 收到")
    void routesToUniqueOwner() {
        RecordingHandler gate = new RecordingHandler();
        RecordingHandler scene = new RecordingHandler();
        gate.owned.add(ConnectionServerType.CENTRAL_SERVER);   // Gate 拥有 CS 发来的消息
        manager.registerServerMessageHandler(ConnectionServerType.GATE_SERVER, gate);
        manager.registerServerMessageHandler(ConnectionServerType.SCENE_SERVER, scene);

        manager.routeServerMessage(ConnectionServerType.CENTRAL_SERVER, 24581, new byte[]{1}, null);

        assertEquals(List.of(24581), gate.handled, "Gate SHALL 收到 CSToGS.OrderPostToGC");
        assertTrue(scene.handled.isEmpty(), "Scene SHALL NOT 收到不属于它的消息");
    }

    @Test
    @DisplayName("注册顺序 SHALL NOT 影响路由结果")
    void registrationOrderDoesNotMatter() {
        RecordingHandler gate = new RecordingHandler();
        RecordingHandler scene = new RecordingHandler();
        gate.owned.add(ConnectionServerType.CENTRAL_SERVER);
        // 先注册 Scene（它没有归属），再注册 Gate
        manager.registerServerMessageHandler(ConnectionServerType.SCENE_SERVER, scene);
        manager.registerServerMessageHandler(ConnectionServerType.GATE_SERVER, gate);

        manager.routeServerMessage(ConnectionServerType.CENTRAL_SERVER, 24581, new byte[]{1}, null);

        assertTrue(scene.handled.isEmpty(), "先注册但不拥有该消息的服务器 SHALL NOT 收到");
        assertEquals(List.of(24581), gate.handled);
    }

    @Test
    @DisplayName("无归属时 SHALL 不投递给任何服务器")
    void dropsWhenNoOwner() {
        RecordingHandler gate = new RecordingHandler();
        RecordingHandler scene = new RecordingHandler();
        manager.registerServerMessageHandler(ConnectionServerType.GATE_SERVER, gate);
        manager.registerServerMessageHandler(ConnectionServerType.SCENE_SERVER, scene);

        manager.routeServerMessage(ConnectionServerType.CENTRAL_SERVER, 24581, new byte[]{1}, null);

        assertTrue(gate.handled.isEmpty());
        assertTrue(scene.handled.isEmpty());
    }

    @Test
    @DisplayName("多归属时 SHALL 拒绝投递，不静默挑一个")
    void refusesToRouteWhenAmbiguous() {
        RecordingHandler gate = new RecordingHandler();
        RecordingHandler scene = new RecordingHandler();
        gate.owned.add(ConnectionServerType.CENTRAL_SERVER);
        scene.owned.add(ConnectionServerType.CENTRAL_SERVER);
        manager.registerServerMessageHandler(ConnectionServerType.GATE_SERVER, gate);
        manager.registerServerMessageHandler(ConnectionServerType.SCENE_SERVER, scene);

        manager.routeServerMessage(ConnectionServerType.CENTRAL_SERVER, 24581, new byte[]{1}, null);

        assertTrue(gate.handled.isEmpty(), "归属冲突时 SHALL NOT 投给第一个注册者");
        assertTrue(scene.handled.isEmpty());
    }

    @Test
    @DisplayName("同一本地身份重复注册 SHALL 幂等，不产生伪多归属")
    void repeatedRegistrationIsIdempotent() {
        RecordingHandler first = new RecordingHandler();
        RecordingHandler second = new RecordingHandler();
        second.owned.add(ConnectionServerType.CENTRAL_SERVER);
        manager.registerServerMessageHandler(ConnectionServerType.GATE_SERVER, first);
        manager.registerServerMessageHandler(ConnectionServerType.GATE_SERVER, second);

        assertEquals(1, manager.getServerMessageHandlerCount());
        manager.routeServerMessage(ConnectionServerType.CENTRAL_SERVER, 24581, new byte[]{1}, null);

        assertTrue(first.handled.isEmpty(), "被替换的旧处理器 SHALL NOT 再收到消息");
        assertEquals(List.of(24581), second.handled);
    }

    /** 记录 handle 调用的测试替身；owned 里的来源类型即“本服务器拥有该消息”。 */
    private static final class RecordingHandler implements ServerMessageHandler {
        private final Set<ConnectionServerType> owned = new java.util.HashSet<>();

        private final List<Integer> handled = new ArrayList<>();

        @Override
        public boolean owns(ConnectionServerType sourceType, int messageId) {
            return owned.contains(sourceType);
        }

        @Override
        public void handle(ConnectionServerType sourceType, int messageId, byte[] messageData,
            io.netty.channel.ChannelHandlerContext ctx) {
            handled.add(messageId);
        }
    }
}
