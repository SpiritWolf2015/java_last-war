package com.gzc.just.play.last.war.robotclient;

import java.util.function.Function;

/** 锁对象分配器：computeIfAbsent 的具名映射函数，保持原子分配语义且避免 lambda。 */
public class LockAllocator implements Function<String, Object> {

    @Override
    public Object apply(String key) {
        return new Object();
    }
}
