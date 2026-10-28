package com.gzc.just.play.last.war.common.share.cache;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 统一缓存服务接口
 * 为All-in-One开发模式提供统一的缓存抽象层
 * 支持Redis和Caffeine双实现
 */
public interface UnifiedCacheService {
    
    /**
     * 获取缓存值
     */
    <T> T get(String key, Class<T> clazz);
    
    /**
     * 设置缓存值（默认过期时间）
     */
    void set(String key, Object value);
    
    /**
     * 设置缓存值（带过期时间）
     */
    void set(String key, Object value, long timeout, TimeUnit timeUnit);
    
    /**
     * 设置缓存值（带过期时间，单位：秒）
     */
    void set(String key, Object value, long timeoutSeconds);
    
    /**
     * 设置缓存值（带Duration过期时间）
     */
    void set(String key, Object value, Duration duration);
    
    /**
     * 删除缓存
     */
    void delete(String key);
    
    /**
     * 批量删除缓存
     */
    void delete(Collection<String> keys);
    
    /**
     * 删除匹配模式的缓存
     */
    void deleteByPattern(String pattern);
    
    /**
     * 检查缓存是否存在
     */
    boolean exists(String key);
    
    /**
     * 获取或设置缓存（使用Supplier）
     */
    <T> T getOrSet(String key, Supplier<T> supplier, Class<T> clazz);
    
    /**
     * 获取或设置缓存（使用Supplier，带过期时间）
     */
    <T> T getOrSet(String key, Supplier<T> supplier, Class<T> clazz, long timeoutSeconds);
    
    /**
     * 批量获取缓存
     */
    <T> Map<String, T> multiGet(Collection<String> keys, Class<T> clazz);
    
    /**
     * 原子递增
     */
    Long increment(String key);
    
    /**
     * 原子递增（指定增量）
     */
    Long increment(String key, long delta);
    
    /**
     * 原子递减
     */
    Long decrement(String key);
    
    /**
     * 原子递减（指定增量）
     */
    Long decrement(String key, long delta);
    
    /**
     * 设置缓存时间
     */
    boolean expire(String key, long timeout, TimeUnit timeUnit);
    
    /**
     * 获取缓存剩余时间
     */
    Long getExpire(String key, TimeUnit timeUnit);
    
    /**
     * 获取所有匹配模式的键
     */
    Set<String> keys(String pattern);
    
    /**
     * 清空所有缓存
     */
    void clear();
    
    /**
     * 获取缓存统计信息
     */
    Object getStats();
    
    /**
     * 获取缓存类型
     */
    CacheType getCacheType();
    
    /**
     * 缓存类型枚举
     */
    enum CacheType {
        REDIS("Redis"),
        CAFFEINE("Caffeine");
        
        private final String name;
        
        CacheType(String name) {
            this.name = name;
        }
        
        public String getName() {
            return name;
        }
    }
    
    /**
     * 缓存统计信息
     */
    class CacheStats {
        private final long hitCount;
        private final long missCount;
        private final long loadSuccessCount;
        private final long loadFailureCount;
        private final long totalLoadTime;
        private final long evictionCount;
        
        public CacheStats(long hitCount, long missCount, long loadSuccessCount, 
                         long loadFailureCount, long totalLoadTime, long evictionCount) {
            this.hitCount = hitCount;
            this.missCount = missCount;
            this.loadSuccessCount = loadSuccessCount;
            this.loadFailureCount = loadFailureCount;
            this.totalLoadTime = totalLoadTime;
            this.evictionCount = evictionCount;
        }
        
        // Getter 方法
        public long getHitCount() { return hitCount; }
        public long getMissCount() { return missCount; }
        public long getLoadSuccessCount() { return loadSuccessCount; }
        public long getLoadFailureCount() { return loadFailureCount; }
        public long getTotalLoadTime() { return totalLoadTime; }
        public long getEvictionCount() { return evictionCount; }
        
        public long getRequestCount() { return hitCount + missCount; }
        public double getHitRate() { 
            long requestCount = getRequestCount();
            return requestCount == 0 ? 1.0 : (double) hitCount / requestCount; 
        }
        public double getMissRate() { 
            long requestCount = getRequestCount();
            return requestCount == 0 ? 0.0 : (double) missCount / requestCount; 
        }
    }
}