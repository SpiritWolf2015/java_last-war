package com.gzc.just.play.last.war.balanceserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.balanceserver.di.BalanceProcessSingletonSeed;
import com.gzc.just.play.last.war.balanceserver.di.BalanceRootComponent;
import com.gzc.just.play.last.war.balanceserver.di.DaggerBalanceRootComponent;
import com.gzc.just.play.last.war.balanceserver.global.BalanceGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服试点骨架回归：编译期 DI 图的单例绑定、无 tick 节拍、图入口生命周期与命令边界。
 */
@DisplayName("BalanceServer：图入口与全局 actor 试点骨架")
class BalanceProcessGraphSmokeTest {

    private static ServiceDiscovery discoveryWithNoInstances() throws Exception {
        ServiceDiscovery discovery = mock(ServiceDiscovery.class);
        when(discovery.getHealthyInstances(anyString())).thenReturn(Collections.emptyList());
        return discovery;
    }

    @Test
    @DisplayName("根组件 SHALL 提供由图构造的 @Singleton ServerManager 与全局 actor")
    void rootComponentShallProvideSingletonActorAndManager() throws Exception {
        BalanceProcessSingletonSeed seed = new BalanceProcessSingletonSeed(discoveryWithNoInstances());
        BalanceRootComponent component = DaggerBalanceRootComponent.builder()
            .singletonSeed(seed)
            .build();

        assertNotNull(component.globalActor());
        assertSame(component.globalActor(), component.globalActor());
        assertNotNull(component.serverManager());
        assertSame(component.serverManager(), component.serverManager());
        assertEquals(0L, component.globalActor().getTickIntervalMillis());
    }

    @Test
    @DisplayName("图入口 SHALL 接管 ServerManager 生命周期并启停全局 actor")
    void graphEntryShallStartAndStopActor() throws Exception {
        BalanceProcessGraphEntry entry = new BalanceProcessGraphEntry(discoveryWithNoInstances(), List.of());
        entry.initializeGraph();
        try {
            assertNotNull(entry.getGlobalActor());
            assertTrue(entry.getGlobalActor().isRunning());
            assertNotNull(entry.getServerManager());
        } finally {
            entry.shutdownGraph();
        }
        assertFalse(entry.getGlobalActor().isRunning());
    }

    @Test
    @DisplayName("平衡服全局 actor SHALL 串行执行命令且不配置 tick")
    void globalActorShallExecuteSubmittedCommand() throws Exception {
        BalanceGlobalActorRuntime actor = new BalanceGlobalActorRuntime();
        assertEquals(0L, actor.getTickIntervalMillis());
        assertTrue(actor.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(actor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS));
        } finally {
            actor.shutdown();
        }
    }
}
