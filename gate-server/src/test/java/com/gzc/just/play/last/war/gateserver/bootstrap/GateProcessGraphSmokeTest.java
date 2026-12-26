package com.gzc.just.play.last.war.gateserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import io.netty.channel.EventLoopGroup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.gateserver.di.DaggerGateRootComponent;
import com.gzc.just.play.last.war.gateserver.di.GateProcessSingletonSeed;
import com.gzc.just.play.last.war.gateserver.di.GateRootComponent;
import com.gzc.just.play.last.war.gateserver.global.GateActorConsts;
import com.gzc.just.play.last.war.gateserver.global.GateGlobalActorRuntime;

/**
 * 网关服试点骨架回归：DI 图、100ms 全局心跳、图入口生命周期、命令边界与线程归属裁定。
 */
@DisplayName("GateServer：图入口 / 100ms 全局心跳 / 线程归属裁定")
class GateProcessGraphSmokeTest {

    @Test
    @DisplayName("根组件 SHALL 提供 @Singleton 全局 actor 并原样转发 seed 对象")
    void rootComponentShallProvideSingletonActorAndSeedObjects() {
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        GateServerConnector connector = mock(GateServerConnector.class);
        GateProcessSingletonSeed seed = new GateProcessSingletonSeed(connectionManager, connector);
        GateRootComponent component = DaggerGateRootComponent.builder()
            .singletonSeed(seed)
            .build();

        assertNotNull(component.globalActor());
        assertSame(component.globalActor(), component.globalActor());
        assertSame(connectionManager, component.serverConnectionManager());
        assertEquals(GateActorConsts.TICK_INTERVAL_MILLIS, component.globalActor().getTickIntervalMillis());
    }

    @Test
    @DisplayName("图入口 SHALL 由显式 init / close 启动与停止全局 actor")
    void graphEntryShallStartAndStopActor() {
        GateProcessGraphEntry entry = new GateProcessGraphEntry(
            mock(ServerConnectionManager.class), mock(GateServerConnector.class), List.of());
        entry.initializeGraph();
        try {
            assertNotNull(entry.getGlobalActor());
            assertTrue(entry.getGlobalActor().isRunning());
        } finally {
            entry.shutdownGraph();
        }
        assertFalse(entry.getGlobalActor().isRunning());
    }

    @Test
    @DisplayName("100ms 全局心跳 SHALL 在启动后周期性推进探针")
    void tickProbeShallAdvanceOnStart() throws Exception {
        GateGlobalActorRuntime actor = new GateGlobalActorRuntime();
        assertEquals(100L, actor.getTickIntervalMillis());
        AtomicLong observed = new AtomicLong();
        assertEquals(0L, observed.get());
        assertTrue(actor.start());
        try {
            long deadline = System.currentTimeMillis() + 2000L;
            while (observed.get() < 2 && System.currentTimeMillis() < deadline) {
                assertTrue(actor.submitTickCountQuery(observed::set));
                Thread.sleep(10L);
            }
            assertTrue(observed.get() >= 2);
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("配置 100ms tick 时命令 SHALL 仍能及时执行")
    void commandsShouldStillExecuteWithTickConfigured() throws Exception {
        GateGlobalActorRuntime actor = new GateGlobalActorRuntime();
        assertTrue(actor.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(actor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS));
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("裁定：基础设施线程 SHALL 保留，图入口 SHALL NOT 持有 ExecutorService / EventLoopGroup")
    void infrastructureThreadsShallRemainPerRuling() throws Exception {
        for (Field field : GateProcessGraphEntry.class.getDeclaredFields()) {
            assertFalse(ExecutorService.class.isAssignableFrom(field.getType()),
                "GateProcessGraphEntry must not own an executor: " + field.getName());
            assertFalse(EventLoopGroup.class.isAssignableFrom(field.getType()),
                "GateProcessGraphEntry must not own an event loop group: " + field.getName());
        }
        assertNotNull(ServerConnectionManager.class.getDeclaredField("scheduler"));
        assertTrue(VirtualThreadNettyServer.class.isAssignableFrom(GateNettyServer.class));
    }
}
