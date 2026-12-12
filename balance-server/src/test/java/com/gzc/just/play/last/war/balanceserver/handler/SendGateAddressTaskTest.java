package com.gzc.just.play.last.war.balanceserver.handler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

/** 下发 Gate 地址的具名异步任务单测（场景 B1.1）。 */
class SendGateAddressTaskTest {

    /** run 把上下文、登录消息与令牌转发给 handler。 */
    @Test
    void shouldDelegateToHandler() {
        BalanceLoginHandler handler = mock(BalanceLoginHandler.class);
        SendGateAddressTask task = new SendGateAddressTask(handler, null, null, "token-1");

        task.run();

        verify(handler).sendGateAddressSafely(null, null, "token-1");
    }
}
