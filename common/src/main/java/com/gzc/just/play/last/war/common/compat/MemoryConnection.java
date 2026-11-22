package com.gzc.just.play.last.war.common.compat;

/** 内存 Redis 连接实现（顶层具名类）。 */
public class MemoryConnection implements RedisConnection {

    private final RedisStore store;

    /**
     * 构造连接。
     *
     * @param store 状态仓库
     */
    public MemoryConnection(RedisStore store) {
        this.store = store;
    }

    @Override
    public void flushDb() {
        store.flush();
    }

    @Override
    public void flushAll() {
        store.flush();
    }
}
