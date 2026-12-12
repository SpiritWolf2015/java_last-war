package com.gzc.just.play.last.war.balanceserver.bootstrap;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

/** 平衡服关闭钩子任务的单测（场景 B1.1）。 */
class BalanceShutdownTaskTest {

    /** run 触发显式装配入口的关闭回调。 */
    @Test
    void shouldCloseBootstrap() {
        BalanceRuntimeBootstrap bootstrap = mock(BalanceRuntimeBootstrap.class);

        new BalanceShutdownTask(bootstrap).run();

        verify(bootstrap).close();
    }
}
