package com.gzc.just.play.last.war.robotclient;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/** 重连标记分配器：computeIfAbsent 的具名映射函数，保持原子分配语义且避免 lambda。 */
public class ReconnectFlagAllocator implements Function<Long, AtomicBoolean> {

    @Override
    public AtomicBoolean apply(Long key) {
        return new AtomicBoolean(false);
    }
}
