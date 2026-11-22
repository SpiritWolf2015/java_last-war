package com.gzc.just.play.last.war.common.compat;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 内存哈希操作实现（顶层具名类，替代 lambda）。
 *
 * @param <H> 键类型
 * @param <K> 字段类型
 * @param <V> 值类型
 */
public class MemoryHashOperations<H, K, V> implements HashOperations<H, K, V> {

    private final RedisStore store;

    /**
     * 构造哈希操作。
     *
     * @param store 状态仓库
     */
    public MemoryHashOperations(RedisStore store) {
        this.store = store;
    }

    @Override
    public void put(H key, K hashKey, V value) {
        store.putHash(key, hashKey, value);
    }

    @Override
    public V get(H key, Object hashKey) {
        @SuppressWarnings("unchecked")
        V value = (V) store.getHash(key, hashKey);
        return value;
    }

    @Override
    public Map<K, V> entries(H key) {
        Map<Object, Object> source = store.hashEntries(key);
        Map<K, V> result = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> entry : source.entrySet()) {
            @SuppressWarnings("unchecked")
            K hashKey = (K) entry.getKey();
            @SuppressWarnings("unchecked")
            V value = (V) entry.getValue();
            result.put(hashKey, value);
        }
        return result;
    }

    @Override
    public Boolean hasKey(H key, Object hashKey) {
        return store.hashHasKey(key, hashKey);
    }

    @Override
    public Long delete(H key, Object... hashKeys) {
        return store.deleteHash(key, hashKeys);
    }
}
