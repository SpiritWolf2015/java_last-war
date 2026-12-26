package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.di.CentralProcessSingletonSeed;
import com.gzc.just.play.last.war.centralserver.di.CentralRootComponent;
import com.gzc.just.play.last.war.centralserver.di.DaggerCentralRootComponent;
import com.gzc.just.play.last.war.centralserver.global.CentralActorConsts;
import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/**
 * 中心服图入口回归：DI 图、50ms 驱动时钟、图入口生命周期、命令边界，
 * 以及批次 8.2c-6b 定时调度器收敛、8.2c-6c 短异步收敛与三项裁定下的边界。
 */
@DisplayName("CentralServer：图入口 / 50ms 驱动时钟 / 定时与短异步收敛")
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
        assertEquals(CentralActorConsts.TICK_INTERVAL_MILLIS, component.globalActor().getTickIntervalMillis());
    }

    @Test
    @DisplayName("图入口 SHALL 由显式 init / close 启动与停止全局 actor")
    void graphEntryShallStartAndStopActor() {
        CentralProcessGraphEntry entry = new CentralProcessGraphEntry(
            mock(CentralServerConfig.class), mock(ServerConnectionManager.class),
            mock(MatchmakingService.class), mock(BattleManager.class),
            mock(GuildManager.class), mock(InventoryManager.class), mock(QuestManager.class), List.of());
        entry.initializeGraph();
        try {
            assertNotNull(entry.getGlobalActor());
            assertTrue(entry.getGlobalActor().isRunning());
            // 匹配判定 + 过期战斗清理两个任务；Java 自造 ProcessMatchingTask 已删除
            assertEquals(2, entry.getGlobalActor().getPeriodicTaskCount());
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
    @DisplayName("配置 50ms tick 时命令 SHALL 仍能及时执行")
    void commandsShouldStillExecuteWithTickConfigured() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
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
    @DisplayName("裁定：定时调度器与 8 处短异步 SHALL 收敛，持久化消费者与死字段保持原样")
    void schedulersShallBeConvergedPerRuling() throws Exception {
        for (Field field : CentralProcessGraphEntry.class.getDeclaredFields()) {
            assertFalse(ExecutorService.class.isAssignableFrom(field.getType()),
                "CentralProcessGraphEntry must not own an executor: " + field.getName());
            assertFalse(ScheduledExecutorService.class.isAssignableFrom(field.getType()),
                "CentralProcessGraphEntry must not own a scheduler: " + field.getName());
        }
        // 8.2c-6b：两个独立定时调度器已移除，SHALL NOT 残留 ScheduledExecutorService 字段
        assertThrows(NoSuchFieldException.class, () -> MatchmakingService.class.getDeclaredField("scheduler"));
        assertThrows(NoSuchFieldException.class, () -> BattleManager.class.getDeclaredField("scheduler"));
        // C++ 考古结论（activate-battle-full-chain S1）：匹配判定间隔收敛为 c_matcherDelay=100ms；
        // 自造队列的 MATCHING_INTERVAL_MILLIS 已由 register-central-battle-chain-residual-gaps 删除
        assertEquals(100L, CentralProcessGraphEntry.MATCH_MGR_UPDATE_INTERVAL_MILLIS);
        assertEquals(60_000L, CentralProcessGraphEntry.BATTLE_CLEANUP_INTERVAL_MILLIS);
        // 8.2c-6c：三个独立短异步线程池已移除，改为可注入的桥接执行器
        assertThrows(NoSuchFieldException.class, () -> GuildManager.class.getDeclaredField("executorService"));
        assertThrows(NoSuchFieldException.class, () -> InventoryManager.class.getDeclaredField("executorService"));
        assertThrows(NoSuchFieldException.class, () -> QuestManager.class.getDeclaredField("executorService"));
        assertNotNull(GuildManager.class.getDeclaredField("actorExecutor"));
        assertNotNull(InventoryManager.class.getDeclaredField("actorExecutor"));
        assertNotNull(QuestManager.class.getDeclaredField("actorExecutor"));
        // 裁定③：死字段不删
        assertNotNull(BattleManager.class.getDeclaredField("asyncGuardTask"));
        // 裁定②：持久化消费者保留独立 I/O executor
        assertNotNull(AsyncPersistenceManager.class.getDeclaredField("executorService"));
    }

    @Test
    @DisplayName("图入口 SHALL 把全局 actor 桥接执行器注入三个 Manager")
    void graphEntryShallInjectActorExecutor() {
        GuildManager guildManager = mock(GuildManager.class);
        InventoryManager inventoryManager = mock(InventoryManager.class);
        QuestManager questManager = mock(QuestManager.class);
        CentralProcessGraphEntry entry = new CentralProcessGraphEntry(
            mock(CentralServerConfig.class), mock(ServerConnectionManager.class),
            mock(MatchmakingService.class), mock(BattleManager.class),
            guildManager, inventoryManager, questManager, List.of());
        entry.initializeGraph();
        try {
            verify(guildManager).setActorExecutor(any(Executor.class));
            verify(inventoryManager).setActorExecutor(any(Executor.class));
            verify(questManager).setActorExecutor(any(Executor.class));
        } finally {
            entry.shutdownGraph();
        }
    }
}
