package com.gzc.just.play.last.war.common.compat;

import java.util.concurrent.TimeUnit;

/**
 * 内存值操作实现（顶层具名类，替代 lambda）。
 *
 * @param <K> 键类型
 * @param <V> 值类型
 */
public class MemoryValueOperations<K, V> implements ValueOperations<K, V> {

    private final RedisStore store;

    /**
     * 构造值操作。
     *
     * @param store 状态仓库
     */
    public MemoryValueOperations(RedisStore store) {
        this.store = store;
    }

    @Override
    public void set(K key, V value) {
        store.putValue(key, value);
    }

    @Override
    public void set(K key, V value, long timeout, TimeUnit unit) {
        store.putValue(key, value);
        store.expire(key, timeout, unit);
    }

    @Override
    public V get(Object key) {
        @SuppressWarnings("unchecked")
        V value = (V) store.getValue(key);
        return value;
    }

    @Override
    public Long increment(K key, long delta) {
        return store.increment(key, delta);
    }

    @Override
    public Long increment(K key) {
        return store.increment(key, 1L);
    }
}
