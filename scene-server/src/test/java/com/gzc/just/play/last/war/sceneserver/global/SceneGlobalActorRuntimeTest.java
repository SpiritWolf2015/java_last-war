package com.gzc.just.play.last.war.sceneserver.global;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalInbox;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/**
 * 进程全局 actor 的命令边界测试：串行执行、队列满显式失败、异常兜底、shutdown 拒收。
 */
@DisplayName("SceneGlobalActorRuntime：进程全局 actor 的命令边界")
class SceneGlobalActorRuntimeTest {

    @Test
    @DisplayName("命令 SHALL 按投递顺序串行执行")
    void commandsShouldExecuteSeriallyInSubmitOrder() throws Exception {
        SceneGlobalActorRuntime runtime = new SceneGlobalActorRuntime();
        assertTrue(runtime.start());
        try {
            List<Integer> executed = new ArrayList<>();
            CountDownLatch done = new CountDownLatch(3);
            for (int i = 0; i < 3; i++) {
                int index = i;
                assertTrue(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, () -> {
                    executed.add(index);
                    done.countDown();
                }));
            }
            assertTrue(done.await(2, TimeUnit.SECONDS));
            assertEquals(List.of(0, 1, 2), executed);
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    @DisplayName("队列满 SHALL 显式失败而非静默丢弃")
    void inboxShouldRejectWhenFull() {
        ProcessGlobalInbox inbox = new ProcessGlobalInbox(1);
        assertTrue(inbox.offer(() -> {
        }));
        assertFalse(inbox.offer(() -> {
        }));
        assertEquals(1, inbox.size());
    }

    @Test
    @DisplayName("单条命令异常 SHALL 被兜底且 actor 继续执行后续命令")
    void exceptionShouldNotStopActor() throws Exception {
        SceneGlobalActorRuntime runtime = new SceneGlobalActorRuntime();
        assertTrue(runtime.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, () -> {
                throw new IllegalStateException("boom");
            }));
            assertTrue(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS));
            assertTrue(runtime.isRunning());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    @DisplayName("shutdown 后 SHALL 拒收新命令")
    void shouldRejectCommandsAfterShutdown() {
        SceneGlobalActorRuntime runtime = new SceneGlobalActorRuntime();
        assertTrue(runtime.start());
        runtime.shutdown();
        assertFalse(runtime.isRunning());
        assertFalse(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, () -> {
        }));
    }
}
