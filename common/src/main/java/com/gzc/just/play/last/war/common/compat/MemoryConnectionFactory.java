package com.gzc.just.play.last.war.common.compat;

/** 内存 Redis 连接工厂实现（顶层具名类）。 */
public class MemoryConnectionFactory implements RedisConnectionFactory {

    private final RedisStore store;

    /**
     * 构造连接工厂。
     *
     * @param store 状态仓库
     */
    public MemoryConnectionFactory(RedisStore store) {
        this.store = store;
    }

    @Override
    public RedisConnection getConnection() {
        return new MemoryConnection(store);
    }
}
