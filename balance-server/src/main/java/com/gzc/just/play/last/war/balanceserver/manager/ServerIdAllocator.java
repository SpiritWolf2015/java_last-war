package com.gzc.just.play.last.war.balanceserver.manager;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/** 服务器 ID 分配器：computeIfAbsent 的具名映射函数，保持原子分配语义且避免 lambda。 */
public class ServerIdAllocator implements Function<String, Long> {

    private final AtomicLong generator;

    /**
     * 构造分配器。
     *
     * @param generator 进程级 ID 序列
     */
    public ServerIdAllocator(AtomicLong generator) {
        this.generator = generator;
    }

    @Override
    public Long apply(String key) {
        return generator.incrementAndGet();
    }
}
