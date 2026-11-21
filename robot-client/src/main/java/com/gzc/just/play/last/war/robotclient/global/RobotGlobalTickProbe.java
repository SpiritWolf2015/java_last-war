package com.gzc.just.play.last.war.robotclient.global;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongConsumer;

/** 全局心跳探针：把 tick lambda 改写为具名 LongConsumer。 */
public class RobotGlobalTickProbe implements LongConsumer {

    private final AtomicLong tickCount;

    /**
     * 构造探针。
     *
     * @param tickCount tick 累计计数
     */
    public RobotGlobalTickProbe(AtomicLong tickCount) {
        this.tickCount = tickCount;
    }

    @Override
    public void accept(long nowMillis) {
        tickCount.incrementAndGet();
    }
}
