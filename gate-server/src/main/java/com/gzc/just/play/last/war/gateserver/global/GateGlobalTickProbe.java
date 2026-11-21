package com.gzc.just.play.last.war.gateserver.global;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongConsumer;

/** 全局心跳探针：把原本的 tick lambda 改写为具名顶层类，满足 JVM 热更友好规范 H2。 */
public class GateGlobalTickProbe implements LongConsumer {

    private final AtomicLong tickCount;

    /**
     * 构造探针。
     *
     * @param tickCount tick 累计计数
     */
    public GateGlobalTickProbe(AtomicLong tickCount) {
        this.tickCount = tickCount;
    }

    @Override
    public void accept(long nowMillis) {
        tickCount.incrementAndGet();
    }
}
