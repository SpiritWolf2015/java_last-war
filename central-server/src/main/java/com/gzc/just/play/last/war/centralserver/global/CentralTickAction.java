package com.gzc.just.play.last.war.centralserver.global;

import java.util.function.LongConsumer;

/** 全局 actor tick 回调，替代 state::onTick 方法引用（JVM 热更 H2）。 */
public class CentralTickAction implements LongConsumer {

    private final TickState state;

    /** 构造回调。 */
    public CentralTickAction(TickState state) {
        this.state = state;
    }

    @Override
    public void accept(long nowMillis) {
        state.onTick(nowMillis);
    }
}
