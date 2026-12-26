package com.gzc.just.play.last.war.robotclient.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.NettyRobotClient;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.di.DaggerRobotRootComponent;
import com.gzc.just.play.last.war.robotclient.di.RobotProcessSingletonSeed;
import com.gzc.just.play.last.war.robotclient.di.RobotRootComponent;
import com.gzc.just.play.last.war.robotclient.global.RobotActorConsts;
import com.gzc.just.play.last.war.robotclient.global.RobotGlobalActorRuntime;

/**
 * 机器人客户端试点骨架回归：DI 图、首个 tick 节拍、图入口生命周期、命令边界与执行器裁定。
 */
@DisplayName("RobotClient：图入口 / tick 节拍 / 执行器裁定")
class RobotProcessGraphSmokeTest {

    @Test
    @DisplayName("根组件 SHALL 提供 @Singleton 全局 actor 并原样转发 seed 对象")
    void rootComponentShallProvideSingletonActorAndSeedObjects() {
        RobotClientProperties properties = mock(RobotClientProperties.class);
        NacosServiceWatcher watcher = mock(NacosServiceWatcher.class);
        RobotClientManager manager = mock(RobotClientManager.class);
        RobotProcessSingletonSeed seed = new RobotProcessSingletonSeed(properties, watcher, manager);
        RobotRootComponent component = DaggerRobotRootComponent.builder()
            .singletonSeed(seed)
            .build();

        assertNotNull(component.globalActor());
        assertSame(component.globalActor(), component.globalActor());
        assertSame(manager, component.robotClientManager());
        assertEquals(RobotActorConsts.TICK_INTERVAL_MILLIS, component.globalActor().getTickIntervalMillis());
    }

    @Test
    @DisplayName("图入口 SHALL 由启动壳显式启动 / 停止带 tick 的全局 actor")
    void graphEntryShallStartAndStopActor() {
        RobotClientProperties properties = mock(RobotClientProperties.class);
        when(properties.isEnabled()).thenReturn(true);
        RobotProcessGraphEntry entry = new RobotProcessGraphEntry(
            properties, mock(NacosServiceWatcher.class), mock(RobotClientManager.class));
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
    @DisplayName("50ms tick 节拍 SHALL 在启动后周期性推进探针")
    void tickProbeShallAdvanceOnStart() throws Exception {
        RobotGlobalActorRuntime actor = new RobotGlobalActorRuntime();
        assertEquals(50L, actor.getTickIntervalMillis());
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
    @DisplayName("配置 tick 时命令 SHALL 仍能及时执行")
    void commandsShouldStillExecuteWithTickConfigured() throws Exception {
        RobotGlobalActorRuntime actor = new RobotGlobalActorRuntime();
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
    @DisplayName("收敛：管理侧两类执行器 SHALL 退场，图入口 SHALL NOT 持有 ExecutorService")
    void managerExecutorsShallBeConvergedToGlobalActor() throws Exception {
        for (Field field : RobotProcessGraphEntry.class.getDeclaredFields()) {
            assertFalse(ExecutorService.class.isAssignableFrom(field.getType()),
                "RobotProcessGraphEntry must not own an executor: " + field.getName());
        }
        for (Field field : RobotClientManager.class.getDeclaredFields()) {
            assertFalse(ExecutorService.class.isAssignableFrom(field.getType()),
                "RobotClientManager must not own an executor: " + field.getName());
        }
        assertNotNull(RobotClientManager.class.getDeclaredField("globalActor"));
        assertNotNull(NettyRobotClient.class.getDeclaredField("asyncExecutor"));
    }
}
