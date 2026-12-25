package com.gzc.just.play.last.war.robotclient.global;

import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/** 全局心跳探针：把 tick lambda 改写为具名 LongConsumer。 */
public class RobotGlobalTickProbe implements LongConsumer, LongSupplier {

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
