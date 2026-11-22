package com.gzc.just.play.last.war.common.compat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Redis 模板（无 Spring 依赖的自有等价类型，进程内内存实现）。
 *
 * <p>CLUSTER 形态的真实 Redis/Jedis 接入登记后续 change；本实现覆盖本工程实际调用的
 * {@code opsForValue} / {@code opsForHash} / {@code delete} / {@code hasKey} /
 * {@code expire} / {@code getExpire} / {@code keys} 语义。
 *
 * @param <K> 键类型
 * @param <V> 值类型
 */
public class RedisTemplate<K, V> {

    private final RedisStore store = new RedisStore();

    private RedisConnectionFactory connectionFactory = new MemoryConnectionFactory(store);

    private Object keySerializer;

    private Object valueSerializer;

    private Object hashKeySerializer;

    private Object hashValueSerializer;

    /**
     * 设置键序列化器。
     *
     * @param serializer 序列化器
     */
    public void setKeySerializer(Object serializer) {
        this.keySerializer = serializer;
    }

    /**
     * 设置值序列化器。
     *
     * @param serializer 序列化器
     */
    public void setValueSerializer(Object serializer) {
        this.valueSerializer = serializer;
    }

    /**
     * 设置哈希键序列化器。
     *
     * @param serializer 序列化器
     */
    public void setHashKeySerializer(Object serializer) {
        this.hashKeySerializer = serializer;
    }

    /**
     * 设置哈希值序列化器。
     *
     * @param serializer 序列化器
     */
    public void setHashValueSerializer(Object serializer) {
        this.hashValueSerializer = serializer;
    }

    /**
     * 设置连接工厂。
     *
     * @param factory 连接工厂
     */
    public void setConnectionFactory(RedisConnectionFactory factory) {
        this.connectionFactory = factory == null ? new MemoryConnectionFactory(store) : factory;
    }

    /** @return 连接工厂 */
    public RedisConnectionFactory getConnectionFactory() {
        return connectionFactory;
    }

    /** 属性设置完成钩子（内存实现无需初始化）。 */
    public void afterPropertiesSet() {
    }

    /** @return 值操作视图 */
    public ValueOperations<K, V> opsForValue() {
        return new MemoryValueOperations<>(store);
    }

    /** @return 哈希操作视图 */
    public HashOperations<K, Object, Object> opsForHash() {
        return new MemoryHashOperations<>(store);
    }

    /**
     * 删除键。
     *
     * @param key 键
     * @return 是否删除成功
     */
    public Boolean delete(K key) {
        boolean removed = store.removeValue(key) != null;
        store.removeHash(key);
        store.removeExpire(key);
        return removed;
    }

    /**
     * 批量删除键。
     *
     * @param keys 键集合
     * @return 删除数量
     */
    public Long delete(Collection<K> keys) {
        long count = 0;
        for (K key : keys) {
            if (Boolean.TRUE.equals(delete(key))) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断键存在。
     *
     * @param key 键
     * @return 是否存在
     */
    public Boolean hasKey(K key) {
        return store.hasKey(key);
    }

    /**
     * 设置过期时间。
     *
     * @param key 键
     * @param timeout 时长
     * @param unit 时间单位
     * @return 是否设置成功
     */
    public Boolean expire(K key, long timeout, TimeUnit unit) {
        store.expire(key, timeout, unit);
        return true;
    }

    /**
     * 设置过期时间。
     *
     * @param key 键
     * @param ttl 过期时长
     * @return 是否设置成功
     */
    public Boolean expire(K key, Duration ttl) {
        return expire(key, ttl.getSeconds(), TimeUnit.SECONDS);
    }

    /**
     * 获取剩余过期时间。
     *
     * @param key 键
     * @param unit 时间单位
     * @return 剩余时间；永不过期 -1，键不存在 -2
     */
    public Long getExpire(K key, TimeUnit unit) {
        return store.getExpire(key, unit);
    }

    /**
     * 按前缀列出键。
     *
     * @param pattern 匹配模式
     * @return 键集合
     */
    public Collection<K> keys(K pattern) {
        List<K> result = new ArrayList<>();
        for (Object key : store.keys(pattern)) {
            @SuppressWarnings("unchecked")
            K typed = (K) key;
            result.add(typed);
        }
        return result;
    }
}
