package com.gzc.just.play.last.war.balanceserver.manager;

import java.util.function.Function;

/** 服务器 ID 分配器：computeIfAbsent 的具名映射函数，保持原子分配语义且避免 lambda。 */
public class ServerIdAllocator implements Function<String, Long> {

    private final ServerIdSequence sequence;

    /**
     * 构造分配器。
     *
     * @param sequence 进程级 ID 序列（仅由全局 actor 线程独占递增）
     */
    public ServerIdAllocator(ServerIdSequence sequence) {
        this.sequence = sequence;
    }

    @Override
    public Long apply(String key) {
        return sequence.nextId();
    }
}
