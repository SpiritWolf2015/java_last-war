package com.gzc.just.play.last.war.common.compat;

import java.util.concurrent.TimeUnit;

/**
 * 值操作视图（无 Spring 依赖的自有等价类型）。
 *
 * @param <K> 键类型
 * @param <V> 值类型
 */
public interface ValueOperations<K, V> {

    /**
     * 写入值。
     *
     * @param key 键
     * @param value 值
     */
    void set(K key, V value);

    /**
     * 写入值并设置过期时间。
     *
     * @param key 键
     * @param value 值
     * @param timeout 时长
     * @param unit 时间单位
     */
    void set(K key, V value, long timeout, TimeUnit unit);

    /**
     * 读取值。
     *
     * @param key 键
     * @return 值，不存在返回 null
     */
    V get(Object key);

    /**
     * 递增计数。
     *
     * @param key 键
     * @param delta 增量
     * @return 递增后的值
     */
    Long increment(K key, long delta);

    /**
     * 递增计数（步长 1）。
     *
     * @param key 键
     * @return 递增后的值
     */
    Long increment(K key);
}
