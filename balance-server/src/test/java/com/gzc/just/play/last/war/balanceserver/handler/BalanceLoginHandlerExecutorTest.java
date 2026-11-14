package com.gzc.just.play.last.war.balanceserver.handler;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 锁定 BalanceLoginHandler 的虚拟线程用法：命名前缀 vt-balance-gateaddr-、销毁后拒绝新任务。
 */
public class BalanceLoginHandlerExecutorTest {

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testGateAddrExecutorThreadNameUsesBusinessPrefix() throws Exception {
        BalanceLoginHandler handler = new BalanceLoginHandler(null, null, 60, 60_000);
        try {
            String name =
                handler.gateAddrExecutor.submit(() -> Thread.currentThread().getName()).get(5, TimeUnit.SECONDS);
            assertTrue(name.startsWith("vt-balance-gateaddr-"), "unexpected thread name: " + name);
        } finally {
            handler.shutdownGateAddrExecutor();
        }
    }

    @Test
    public void testGateAddrExecutorRejectsNewTaskAfterPreDestroy() {
        BalanceLoginHandler handler = new BalanceLoginHandler(null, null, 60, 60_000);
        handler.shutdownGateAddrExecutor();
        assertThrows(RejectedExecutionException.class, () -> handler.gateAddrExecutor.submit(() -> {
        }));
    }
}
