package com.gzc.just.play.last.war.centralserver.global;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 全局 actor 桥接执行器回归：窄依赖委托、参数校验、保留 CompletableFuture 返回契约、
 * 任务在全局 actor 线程内串行执行。
 */
@DisplayName("CentralActorExecutor：全局 actor 桥接执行器")
class CentralActorExecutorTest {

    @Test
    @DisplayName("构造与 execute SHALL 校验非空参数")
    void shallValidateArguments() {
        assertThrows(NullPointerException.class, () -> new CentralActorExecutor(null));
        CentralActorExecutor executor = new CentralActorExecutor((route, command) -> { });
        assertThrows(NullPointerException.class, () -> executor.execute(null));
    }

    @Test
    @DisplayName("execute SHALL 把任务原样委托给 commandSink")
    void executeShallDelegateToSink() {
        List<Runnable> captured = new ArrayList<>();
        CentralActorExecutor executor = new CentralActorExecutor((route, command) -> captured.add(command));
        Runnable task = () -> { };
        executor.execute(task);
        assertEquals(1, captured.size());
        assertEquals(task, captured.get(0));
    }

    @Test
    @DisplayName("supplyAsync SHALL 保留 CompletableFuture 返回契约并在全局 actor 线程执行")
    void supplyAsyncShallKeepFutureContractAndRunOnActorThread() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        assertTrue(actor.start());
        try {
            CentralActorExecutor executor = new CentralActorExecutor(
                (route, command) -> actor.submit(route, command::run));
            AtomicReference<String> result = new AtomicReference<>();
            CountDownLatch done = new CountDownLatch(1);
            CompletableFuture<String> future = CompletableFuture.supplyAsync(
                () -> Thread.currentThread().getName(), executor);
            future.thenAccept(value -> {
                result.set(value);
                done.countDown();
            });
            assertTrue(done.await(2, TimeUnit.SECONDS), "future should complete on actor thread");
            assertTrue(result.get().contains("central-global-actor"),
                "supplier should run on global actor thread, actual=" + result.get());
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("多个 supplyAsync 任务 SHALL 在全局 actor 线程内串行执行")
    void tasksShallRunSeriallyOnActorThread() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        assertTrue(actor.start());
        try {
            CentralActorExecutor executor = new CentralActorExecutor(
                (route, command) -> actor.submit(route, command::run));
            List<Integer> order = new ArrayList<>();
            CountDownLatch done = new CountDownLatch(3);
            for (int i = 0; i < 3; i++) {
                int index = i;
                CompletableFuture.runAsync(() -> {
                    order.add(index);
                    done.countDown();
                }, executor);
            }
            assertTrue(done.await(2, TimeUnit.SECONDS));
            assertEquals(List.of(0, 1, 2), order);
        } finally {
            actor.shutdown();
        }
    }
}
