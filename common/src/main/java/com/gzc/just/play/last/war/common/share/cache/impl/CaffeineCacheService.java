package com.gzc.just.play.last.war.common.share.cache.impl;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Caffeine缓存服务实现
 * 为All-in-One开发模式提供高性能本地缓存支持
 */
public class CaffeineCacheService implements UnifiedCacheService {
    
    private static final Logger logger = LoggerFactory.getLogger(CaffeineCacheService.class);
    
    private final Cache<String, Object> cache;
    private final ObjectMapper objectMapper;
    private final Map<String, Long> expirationTimes;
    
    // 默认缓存配置
    private static final long DEFAULT_MAXIMUM_SIZE = 10000;
    private static final long DEFAULT_EXPIRE_AFTER_WRITE = 300; // 5分钟
    private static final long DEFAULT_EXPIRE_AFTER_ACCESS = 180; // 3分钟
    
    public CaffeineCacheService() {
        this.objectMapper = new ObjectMapper();
        this.expirationTimes = new ConcurrentHashMap<>();
        
        // 配置Caffeine缓存
        this.cache = Caffeine.newBuilder()
                .maximumSize(DEFAULT_MAXIMUM_SIZE)
                .expireAfterWrite(Duration.ofSeconds(DEFAULT_EXPIRE_AFTER_WRITE))
                .expireAfterAccess(Duration.ofSeconds(DEFAULT_EXPIRE_AFTER_ACCESS))
                .recordStats()
                .build();
        
        logger.info("Caffeine cache service initialized successfully, maximum cache size: {}", DEFAULT_MAXIMUM_SIZE);
    }
    
    @Override
    public <T> T get(String key, Class<T> clazz) {
        try {
            Object value = cache.getIfPresent(key);
            if (value == null) {
                return null;
            }
            
            // 检查是否已过期
            Long expirationTime = expirationTimes.get(key);
            if (expirationTime != null && System.currentTimeMillis() > expirationTime) {
                cache.invalidate(key);
                expirationTimes.remove(key);
                return null;
            }
            
            if (value.getClass() == clazz) {
                return clazz.cast(value);
            } else if (value instanceof String) {
                return objectMapper.readValue((String) value, clazz);
            } else {
                logger.warn("Cache value type mismatch: key={}, expected={}, actual={}", 
                    key, clazz.getName(), value.getClass().getName());
                return null;
            }
        } catch (JsonProcessingException e) {
            logger.error("Failed to deserialize cache value: key={}, clazz={}", key, clazz.getName(), e);
            return null;
        } catch (Exception e) {
            logger.error("Failed to get cache: key={}", key, e);
            return null;
        }
    }
    
    @Override
    public void set(String key, Object value) {
        set(key, value, DEFAULT_EXPIRE_AFTER_WRITE);
    }
    
    @Override
    public void set(String key, Object value, long timeout, TimeUnit timeUnit) {
        set(key, value, timeUnit.toSeconds(timeout));
    }
    
    @Override
    public void set(String key, Object value, long timeoutSeconds) {
        try {
            Object cacheValue;
            if (value instanceof String) {
                cacheValue = value;
            } else {
                cacheValue = objectMapper.writeValueAsString(value);
            }
            
            cache.put(key, cacheValue);
            
            // 记录过期时间
            if (timeoutSeconds > 0) {
                expirationTimes.put(key, System.currentTimeMillis() + timeoutSeconds * 1000);
            } else {
                expirationTimes.remove(key);
            }
            
            logger.debug("Set cache succeeded: key={}, timeout={}s", key, timeoutSeconds);
        } catch (JsonProcessingException e) {
            logger.error("Failed to serialize cache value: key={}, value={}", key, value, e);
        } catch (Exception e) {
            logger.error("Failed to set cache: key={}, value={}", key, value, e);
        }
    }
    
    @Override
    public void set(String key, Object value, Duration duration) {
        set(key, value, duration.getSeconds());
    }
    
    @Override
    public void delete(String key) {
        try {
            cache.invalidate(key);
            expirationTimes.remove(key);
            logger.debug("Delete cache succeeded: key={}", key);
        } catch (Exception e) {
            logger.error("Failed to delete cache: key={}", key, e);
        }
    }
    
    @Override
    public void delete(Collection<String> keys) {
        try {
            cache.invalidateAll(keys);
            keys.forEach(expirationTimes::remove);
            logger.debug("Batch delete cache succeeded: keys={}", keys);
        } catch (Exception e) {
            logger.error("Failed to batch delete cache: keys={}", keys, e);
        }
    }
    
    @Override
    public void deleteByPattern(String pattern) {
        try {
            Pattern regex = Pattern.compile(pattern.replace("*", ".*"));
            Set<String> keysToDelete = new HashSet<>();
            
            // 遍历所有键，匹配模式
            for (String key : cache.asMap().keySet()) {
                if (regex.matcher(key).matches()) {
                    keysToDelete.add(key);
                }
            }
            
            if (!keysToDelete.isEmpty()) {
                delete(keysToDelete);
            }
            
            logger.debug("Delete cache by pattern succeeded: pattern={}, deleted={}", pattern, keysToDelete.size());
        } catch (Exception e) {
            logger.error("Failed to delete cache by pattern: pattern={}", pattern, e);
        }
    }
    
    @Override
    public boolean exists(String key) {
        try {
            Object value = cache.getIfPresent(key);
            if (value == null) {
                return false;
            }
            
            // 检查是否已过期
            Long expirationTime = expirationTimes.get(key);
            if (expirationTime != null && System.currentTimeMillis() > expirationTime) {
                cache.invalidate(key);
                expirationTimes.remove(key);
                return false;
            }
            
            return true;
        } catch (Exception e) {
            logger.error("Failed to check cache existence: key={}", key, e);
            return false;
        }
    }
    
    @Override
    public <T> T getOrSet(String key, Supplier<T> supplier, Class<T> clazz) {
        return getOrSet(key, supplier, clazz, DEFAULT_EXPIRE_AFTER_WRITE);
    }
    
    @Override
    public <T> T getOrSet(String key, Supplier<T> supplier, Class<T> clazz, long timeoutSeconds) {
        T value = get(key, clazz);
        if (value == null) {
            value = supplier.get();
            if (value != null) {
                set(key, value, timeoutSeconds);
            }
        }
        return value;
    }
    
    @Override
    public <T> Map<String, T> multiGet(Collection<String> keys, Class<T> clazz) {
        try {
            Map<String, T> result = new HashMap<>();
            
            for (String key : keys) {
                T value = get(key, clazz);
                if (value != null) {
                    result.put(key, value);
                }
            }
            
            return result;
        } catch (Exception e) {
            logger.error("Failed to batch get cache: keys={}", keys, e);
            return Collections.emptyMap();
        }
    }
    
    @Override
    public Long increment(String key) {
        return increment(key, 1);
    }
    
    @Override
    public Long increment(String key, long delta) {
        try {
            Long currentValue = get(key, Long.class);
            if (currentValue == null) {
                currentValue = 0L;
            }
            
            Long newValue = currentValue + delta;
            set(key, newValue);
            
            return newValue;
        } catch (Exception e) {
            logger.error("Failed to increase atomically: key={}, delta={}", key, delta, e);
            return null;
        }
    }
    
    @Override
    public Long decrement(String key) {
        return decrement(key, 1);
    }
    
    @Override
    public Long decrement(String key, long delta) {
        return increment(key, -delta);
    }
    
    @Override
    public boolean expire(String key, long timeout, TimeUnit timeUnit) {
        try {
            Object value = cache.getIfPresent(key);
            if (value != null) {
                set(key, value, timeout, timeUnit);
                return true;
            }
            return false;
        } catch (Exception e) {
            logger.error("Failed to set cache expiration: key={}", key, e);
            return false;
        }
    }
    
    @Override
    public Long getExpire(String key, TimeUnit timeUnit) {
        try {
            Long expirationTime = expirationTimes.get(key);
            if (expirationTime == null) {
                return null;
            }
            
            long remainingTime = expirationTime - System.currentTimeMillis();
            if (remainingTime <= 0) {
                return null;
            }
            
            return timeUnit.convert(remainingTime, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            logger.error("Failed to get cache remaining TTL: key={}", key, e);
            return null;
        }
    }
    
    @Override
    public Set<String> keys(String pattern) {
        try {
            Pattern regex = Pattern.compile(pattern.replace("*", ".*"));
            Set<String> matchedKeys = new HashSet<>();
            
            for (String key : cache.asMap().keySet()) {
                if (regex.matcher(key).matches()) {
                    matchedKeys.add(key);
                }
            }
            
            return matchedKeys;
        } catch (Exception e) {
            logger.error("Failed to get keys by pattern: pattern={}", pattern, e);
            return Collections.emptySet();
        }
    }
    
    @Override
    public void clear() {
        try {
            cache.invalidateAll();
            expirationTimes.clear();
            logger.info("Clear all cache succeeded");
        } catch (Exception e) {
            logger.error("Failed to clear all cache", e);
        }
    }
    
    @Override
    public CacheStats getStats() {
        try {
            com.github.benmanes.caffeine.cache.stats.CacheStats stats = cache.stats();
            
            return new CacheStats(
                stats.hitCount(),
                stats.missCount(),
                stats.loadSuccessCount(),
                stats.loadFailureCount(),
                stats.totalLoadTime(),
                stats.evictionCount()
            );
        } catch (Exception e) {
            logger.error("Failed to get cache stats", e);
            return new CacheStats(0, 0, 0, 0, 0, 0);
        }
    }
    
    @Override
    public CacheType getCacheType() {
        return CacheType.CAFFEINE;
    }
    
    /**
     * 获取当前缓存大小
     */
    public long getCurrentSize() {
        return cache.estimatedSize();
    }
    
    /**
     * 获取缓存配置信息
     */
    public Map<String, Object> getConfiguration() {
        Map<String, Object> config = new HashMap<>();
        config.put("maximumSize", DEFAULT_MAXIMUM_SIZE);
        config.put("defaultExpireAfterWrite", DEFAULT_EXPIRE_AFTER_WRITE);
        config.put("defaultExpireAfterAccess", DEFAULT_EXPIRE_AFTER_ACCESS);
        config.put("currentSize", getCurrentSize());
        return config;
    }
}