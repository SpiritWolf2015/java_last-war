package com.gzc.just.play.last.war.common.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Redis 内存状态仓库（无 Spring 依赖）。
 *
 * <p>由 {@link RedisTemplate} 及其操作视图共享，避免引入内部类 / lambda（A10）。
 * 三份状态由持有该模板的模块进程全局 actor 单线程读写（装配期建仓、运行期无越界写），
 * 故用普通 {@code HashMap} 即可，SHALL NOT 用并发容器压住越界写入。
 */
public class RedisStore {

    private final Map<Object, Object> values = new HashMap<>();

    private final Map<Object, Map<Object, Object>> hashes = new HashMap<>();

    private final Map<Object, Long> expires = new HashMap<>();

    /** @param key 键 @param value 值 */
    public void putValue(Object key, Object value) {
        values.put(key, value);
    }

    /** @param key 键 @return 值 */
    public Object getValue(Object key) {
        return values.get(key);
    }

    /** @param key 键 @return 删除的旧值 */
    public Object removeValue(Object key) {
        return values.remove(key);
    }

    /**
     * 递增计数。
     *
     * @param key 键
     * @param delta 增量
     * @return 递增后的值
     */
    public long increment(Object key, long delta) {
        Object current = values.get(key);
        long base;
        if (current instanceof Number number) {
            base = number.longValue();
        } else if (current == null) {
            base = 0L;
        } else {
            base = Long.parseLong(current.toString());
        }
        long next = base + delta;
        values.put(key, next);
        return next;
    }

    /**
     * 写入哈希字段。
     *
     * @param key 键
     * @param hashKey 字段
     * @param value 值
     */
    public void putHash(Object key, Object hashKey, Object value) {
        Map<Object, Object> map = hashes.get(key);
        if (map == null) {
            map = new LinkedHashMap<>();
            hashes.put(key, map);
        }
        map.put(hashKey, value);
    }

    /**
     * 读取哈希字段。
     *
     * @param key 键
     * @param hashKey 字段
     * @return 值
     */
    public Object getHash(Object key, Object hashKey) {
        Map<Object, Object> map = hashes.get(key);
        return map == null ? null : map.get(hashKey);
    }

    /**
     * 读取全部哈希字段。
     *
     * @param key 键
     * @return 字段映射副本
     */
    public Map<Object, Object> hashEntries(Object key) {
        Map<Object, Object> map = hashes.get(key);
        return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
    }

    /**
     * 判断哈希字段存在。
     *
     * @param key 键
     * @param hashKey 字段
     * @return 是否存在
     */
    public boolean hashHasKey(Object key, Object hashKey) {
        Map<Object, Object> map = hashes.get(key);
        return map != null && map.containsKey(hashKey);
    }

    /**
     * 删除哈希键或字段。
     *
     * @param key 键
     * @param hashKeys 字段（为空表示删除整键）
     * @return 删除数量
     */
    public long deleteHash(Object key, Object[] hashKeys) {
        if (hashKeys == null || hashKeys.length == 0) {
            return hashes.remove(key) == null ? 0L : 1L;
        }
        Map<Object, Object> map = hashes.get(key);
        if (map == null) {
            return 0L;
        }
        long count = 0;
        for (Object hashKey : hashKeys) {
            if (map.remove(hashKey) != null) {
                count++;
            }
        }
        return count;
    }

    /** @param key 键 @return 哈希键是否被移除 */
    public Object removeHash(Object key) {
        return hashes.remove(key);
    }

    /**
     * 判断键存在。
     *
     * @param key 键
     * @return 是否存在
     */
    public boolean hasKey(Object key) {
        return values.containsKey(key) || hashes.containsKey(key);
    }

    /**
     * 设置过期时间。
     *
     * @param key 键
     * @param timeout 时长
     * @param unit 时间单位
     */
    public void expire(Object key, long timeout, TimeUnit unit) {
        long seconds = unit.toSeconds(timeout);
        expires.put(key, System.currentTimeMillis() + seconds * 1000L);
    }

    /**
     * 获取剩余过期时间。
     *
     * @param key 键
     * @param unit 时间单位
     * @return 剩余时间；永不过期 -1，键不存在 -2
     */
    public long getExpire(Object key, TimeUnit unit) {
        Long deadline = expires.get(key);
        if (deadline == null) {
            return hasKey(key) ? -1L : -2L;
        }
        long remaining = (deadline - System.currentTimeMillis()) / 1000L;
        return unit.convert(remaining, TimeUnit.SECONDS);
    }

    /** @param key 键 @return 过期记录是否被移除 */
    public Object removeExpire(Object key) {
        return expires.remove(key);
    }

    /**
     * 按前缀列出键。
     *
     * @param pattern 匹配模式（支持 {@code prefix*}）
     * @return 键集合
     */
    public Collection<Object> keys(Object pattern) {
        String prefix = String.valueOf(pattern).replace("*", "");
        List<Object> result = new ArrayList<>();
        for (Object key : values.keySet()) {
            if (String.valueOf(key).startsWith(prefix)) {
                result.add(key);
            }
        }
        return result;
    }

    /** 清空全部状态。 */
    public void flush() {
        values.clear();
        hashes.clear();
        expires.clear();
    }
}
