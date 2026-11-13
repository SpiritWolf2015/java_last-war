package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.di.CentralProcessSingletonSeed;
import com.gzc.just.play.last.war.centralserver.di.CentralRootComponent;
import com.gzc.just.play.last.war.centralserver.di.DaggerCentralRootComponent;
import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/**
 * 中心服图入口回归：DI 图、50ms 驱动时钟、图入口生命周期、命令边界，
 * 以及批次 8.2c-6b 定时调度器收敛与三项裁定下的边界。
 */
@DisplayName("CentralServer：图入口 / 50ms 驱动时钟 / 定时调度器收敛")
class CentralProcessGraphSmokeTest {

    @Test
    @DisplayName("根组件 SHALL 提供 @Singleton 全局 actor 并原样转发 seed 对象")
    void rootComponentShallProvideSingletonActorAndSeedObjects() {
        CentralServerConfig config = mock(CentralServerConfig.class);
        ServerConnectionManager connectionManager = mock(ServerConnectionManager.class);
        MatchmakingService matchmakingService = mock(MatchmakingService.class);
        BattleManager battleManager = mock(BattleManager.class);
        CentralProcessSingletonSeed seed = new CentralProcessSingletonSeed(config, connectionManager,
            matchmakingService, battleManager);
        CentralRootComponent component = DaggerCentralRootComponent.builder()
            .singletonSeed(seed)
            .build();

        assertNotNull(component.globalActor());
        assertSame(component.globalActor(), component.globalActor());
        assertSame(matchmakingService, component.matchmakingService());
        assertEquals(CentralGlobalActorRuntime.TICK_INTERVAL_MILLIS, component.globalActor().getTickIntervalMillis());
    }

    @Test
    @DisplayName("图入口 SHALL 在 @PostConstruct 启动、@PreDestroy 停止全局 actor")
    void graphEntryShallStartAndStopActor() {
        CentralProcessGraphEntry entry = new CentralProcessGraphEntry(
            mock(CentralServerConfig.class), mock(ServerConnectionManager.class),
            mock(MatchmakingService.class), mock(BattleManager.class));
        entry.initializeGraph();
        try {
            assertNotNull(entry.getGlobalActor());
            assertTrue(entry.getGlobalActor().isRunning());
            assertEquals(3, entry.getGlobalActor().getPeriodicTaskCount());
        } finally {
            entry.shutdownGraph();
        }
        assertFalse(entry.getGlobalActor().isRunning());
    }

    @Test
    @DisplayName("50ms 驱动时钟 SHALL 在启动后周期性推进探针")
    void tickProbeShallAdvanceOnStart() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        assertEquals(50L, actor.getTickIntervalMillis());
        assertEquals(0L, actor.getTickCount());
        assertTrue(actor.start());
        try {
            long deadline = System.currentTimeMillis() + 2000L;
            while (actor.getTickCount() < 2 && System.currentTimeMillis() < deadline) {
                Thread.sleep(10L);
            }
            assertTrue(actor.getTickCount() >= 2);
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("配置 50ms tick 时命令 SHALL 仍能及时执行")
    void commandsShouldStillExecuteWithTickConfigured() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        assertTrue(actor.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(actor.submit(done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS));
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("裁定：3 个定时调度器 SHALL 收敛为 tick 任务，持久化/短异步 executor 与死字段保持原样")
    void periodicSchedulersShallBeConvergedPerRuling() throws Exception {
        for (Field field : CentralProcessGraphEntry.class.getDeclaredFields()) {
            assertFalse(ExecutorService.class.isAssignableFrom(field.getType()),
                "CentralProcessGraphEntry must not own an executor: " + field.getName());
            assertFalse(ScheduledExecutorService.class.isAssignableFrom(field.getType()),
                "CentralProcessGraphEntry must not own a scheduler: " + field.getName());
        }
        // 8.2c-6b：两个独立定时调度器已移除，SHALL NOT 残留 ScheduledExecutorService 字段
        assertThrows(NoSuchFieldException.class, () -> MatchmakingService.class.getDeclaredField("scheduler"));
        assertThrows(NoSuchFieldException.class, () -> BattleManager.class.getDeclaredField("scheduler"));
        // 裁定①：触发间隔值保持原样，SHALL NOT 对齐 C++ 100ms
        assertEquals(2000L, CentralProcessGraphEntry.MATCHING_INTERVAL_MILLIS);
        assertEquals(1000L, CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS);
        assertEquals(60_000L, CentralProcessGraphEntry.BATTLE_CLEANUP_INTERVAL_MILLIS);
        // 裁定③：死字段不删
        assertNotNull(BattleManager.class.getDeclaredField("asyncGuardTask"));
        // 裁定② + 8.2c-6c 范围：短异步与持久化消费者保持原样
        assertNotNull(GuildManager.class.getDeclaredField("executorService"));
        assertNotNull(InventoryManager.class.getDeclaredField("executorService"));
        assertNotNull(QuestManager.class.getDeclaredField("executorService"));
        assertNotNull(AsyncPersistenceManager.class.getDeclaredField("executorService"));
    }
}
