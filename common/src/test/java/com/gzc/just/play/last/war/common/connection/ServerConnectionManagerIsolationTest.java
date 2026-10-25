package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ServerConnectionManager 按服务器角色隔离的回归测试。
 *
 * 背景：单例实例被多个角色共用时，连接池按远端 ServerType 聚合会让 gate 与 scene
 * 复用同一条到 central 的连接，导致"这条连接属于谁"无法表达。
 * 现在每个角色一份实例；多实例不能让 Netty 线程数成倍膨胀，也不能误关共享的 EventLoopGroup。
 */
@DisplayName("ServerConnectionManager：按角色隔离与共享事件循环组")
class ServerConnectionManagerIsolationTest {

    private static Object field(Object target, String name) {
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (Exception e) {
            throw new RuntimeException("read field " + name, e);
        }
    }

    @Test
    @DisplayName("两个实例 SHALL 互不共享服务器间消息处理器与角色名")
    void instancesAreIsolated() {
        ServerConnectionManager gate = new ServerConnectionManager("gate", null);
        ServerConnectionManager scene = new ServerConnectionManager("scene", null);
        try {
            assertEquals("gate", gate.getRoleName());
            assertEquals("scene", scene.getRoleName());

            gate.registerServerMessageHandler(ServerConnectionManager.ServerType.GATE_SERVER,
                    new ServerConnectionManager.ServerMessageHandler() {
                        @Override
                        public boolean owns(ServerConnectionManager.ServerType sourceType, int messageId) {
                            return false;
                        }

                        @Override
                        public void handle(ServerConnectionManager.ServerType sourceType, int messageId,
                                           byte[] messageData, io.netty.channel.ChannelHandlerContext ctx) {
                            // no-op
                        }
                    });

            assertEquals(1, gate.getServerMessageHandlerCount());
            assertEquals(0, scene.getServerMessageHandlerCount(), "scene 实例 SHALL NOT 看到 gate 的处理器");
        } finally {
            gate.shutdown();
            scene.shutdown();
        }
    }

    @Test
    @DisplayName("复用共享 EventLoopGroup 时，shutdown() SHALL NOT 关闭共享组")
    void sharedGroupIsNotClosedByInstance() {
        EventLoopGroup shared = new NioEventLoopGroup(1);
        ServerConnectionManager manager = new ServerConnectionManager("gate", shared);
        try {
            assertFalse((boolean) field(manager, "ownsWorkerGroup"), "使用共享组时 ownsWorkerGroup SHALL 为 false");
        } finally {
            manager.shutdown();
        }
        assertFalse(shared.isShutdown(), "实例的 shutdown() SHALL NOT 关闭共享 EventLoopGroup");
        assertFalse(shared.isShuttingDown());
        shared.shutdownGracefully();
    }

    @Test
    @DisplayName("未传共享组时，shutdown() SHALL 关闭自己创建的组")
    void ownedGroupIsClosedByInstance() {
        ServerConnectionManager manager = new ServerConnectionManager("scene", null);
        assertTrue((boolean) field(manager, "ownsWorkerGroup"), "未传共享组时 ownsWorkerGroup SHALL 为 true");
        EventLoopGroup owned = (EventLoopGroup) field(manager, "workerGroup");
        assertNotNull(owned);
        manager.shutdown();
        assertTrue(owned.isShutdown() || owned.isShuttingDown(), "自建组 SHALL 随实例关闭");
    }

    @Test
    @DisplayName("默认构造 SHALL 可用（单测/无 Spring 场景），角色名为 default")
    void defaultConstructorWorks() {
        ServerConnectionManager manager = new ServerConnectionManager();
        try {
            assertEquals("default", manager.getRoleName());
            assertNotNull(field(manager, "workerGroup"));
        } finally {
            manager.shutdown();
        }
    }
}
