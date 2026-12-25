package com.gzc.just.play.last.war.gateserver.global;

import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/** 全局心跳探针：把原本的 tick lambda 改写为具名顶层类，满足 JVM 热更友好规范 H2。 */
public class GateGlobalTickProbe implements LongConsumer, LongSupplier {

    /** 仅由全局 actor 线程独占累加的 tick 计数。 */
    private long tickCount;

    @Override
    public void accept(long nowMillis) {
        tickCount++;
    }

    /** 在 owner 线程内读取累计 tick 计数。 */
    @Override
    public long getAsLong() {
        return tickCount;
    }
}
