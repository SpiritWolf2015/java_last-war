package com.gzc.just.play.last.war.common.share.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Cache manager
 * Provides Redis cache operations, supports common cache functions
 */
@Component("redisCacheManager")
@ConditionalOnClass(RedisConnectionFactory.class)
@ConditionalOnProperty(name = "allinone.enable-redis", havingValue = "true", matchIfMissing = true)
public class CacheManager {

    private static final Logger log = LoggerFactory.getLogger(CacheManager.class);

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    
    // Default expiration time (seconds)
    private static final long DEFAULT_EXPIRE = 3600; // 1 hour
    
    @Autowired(required = false)
    public CacheManager(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }
    
    /**
     * Set cache
     *
     * @param key Cache key
     * @param value Cache value
     */
    public void set(String key, Object value) {
        set(key, value, DEFAULT_EXPIRE);
    }
    
    /**
     * Set cache (with expiration time)
     *
     * @param key Cache key
     * @param value Cache value
     * @param expire Expiration time (seconds)
     */
    public void set(String key, Object value, long expire) {
        try {
            if (value == null) {
                redisTemplate.delete(key);
                return;
            }
            
            // Convert to JSON string
            String jsonValue = objectMapper.writeValueAsString(value);
            
            // Store in Redis
            redisTemplate.opsForValue().set(key, jsonValue, expire, TimeUnit.SECONDS);
            
            log.debug("Cache set: key={}, expire={}s", key, expire);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize value for key: {}", key, e);
        } catch (Exception e) {
            log.error("Failed to set cache for key: {}", key, e);
        }
    }
    
    /**
     * Get cache
     *
     * @param key Cache key
     * @param clazz Target class
     * @return Cache value
     */
    public <T> T get(String key, Class<T> clazz) {
        try {
            String jsonValue = (String) redisTemplate.opsForValue().get(key);
            
            if (jsonValue == null) {
                return null;
            }
            
            // Parse from JSON string
            T value = objectMapper.readValue(jsonValue, clazz);
            
            log.debug("Cache hit: key={}", key);
            return value;
        } catch (Exception e) {
            log.error("Failed to get cache for key: {}", key, e);
            return null;
        }
    }
    
    /**
     * Get cache (with default value)
     *
     * @param key Cache key
     * @param clazz Target class
     * @param defaultValue Default value
     * @return Cache value
     */
    public <T> T get(String key, Class<T> clazz, T defaultValue) {
        T value = get(key, clazz);
        return value != null ? value : defaultValue;
    }
    
    /**
     * Get cache (compute if absent)
     *
     * @param key Cache key
     * @param clazz Target class
     * @param supplier Value supplier
     * @return Cache value
     */
    public <T> T getOrCompute(String key, Class<T> clazz, Supplier<T> supplier) {
        T value = get(key, clazz);
        
        if (value == null) {
            value = supplier.get();
            set(key, value);
        }
        
        return value;
    }
    
    /**
     * Delete cache
     *
     * @param key Cache key
     * @return Whether deletion was successful
     */
    public boolean delete(String key) {
        try {
            Boolean result = redisTemplate.delete(key);
            
            if (Boolean.TRUE.equals(result)) {
                log.debug("Cache deleted: key={}", key);
                return true;
            }
            
            return false;
        } catch (Exception e) {
            log.error("Failed to delete cache for key: {}", key, e);
            return false;
        }
    }
    
    /**
     * Batch delete cache
     *
     * @param keys Collection of cache keys
     * @return Number of successfully deleted keys
     */
    public long delete(Collection<String> keys) {
        try {
            Long result = redisTemplate.delete(keys);
            
            if (result != null) {
                log.debug("Batch cache deleted: count={}", result);
                return result;
            }
            
            return 0;
        } catch (Exception e) {
            log.error("Failed to batch delete cache", e);
            return 0;
        }
    }
    
    /**
     * Check if cache exists
     *
     * @param key Cache key
     * @return Whether cache exists
     */
    public boolean exists(String key) {
        try {
            Boolean result = redisTemplate.hasKey(key);
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.error("Failed to check cache existence for key: {}", key, e);
            return false;
        }
    }
    
    /**
     * Set expiration time for cache
     *
     * @param key Cache key
     * @param expire Expiration time (seconds)
     * @return Whether setting was successful
     */
    public boolean expire(String key, long expire) {
        try {
            Boolean result = redisTemplate.expire(key, expire, TimeUnit.SECONDS);
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.error("Failed to set expiration for key: {}", key, e);
            return false;
        }
    }
    
    /**
     * Get remaining expiration time for cache
     *
     * @param key Cache key
     * @return Remaining time (seconds), -1 if no expiration set, -2 if key does not exist
     */
    public long getExpire(String key) {
        try {
            Long result = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            return result != null ? result : -2;
        } catch (Exception e) {
            log.error("Failed to get expiration for key: {}", key, e);
            return -2;
        }
    }
    
    /**
     * Increment numeric cache value
     *
     * @param key Cache key
     * @param delta Increment value
     * @return Incremented value
     */
    public long increment(String key, long delta) {
        try {
            Long result = redisTemplate.opsForValue().increment(key, delta);
            
            if (result != null) {
                log.debug("Cache incremented: key={}, delta={}, result={}", key, delta, result);
                return result;
            }
            
            return 0;
        } catch (Exception e) {
            log.error("Failed to increment cache for key: {}", key, e);
            return 0;
        }
    }
    
    /**
     * Get all keys matching pattern
     *
     * @param pattern Key pattern
     * @return Collection of matching keys
     */
    public Collection<String> keys(String pattern) {
        try {
            return redisTemplate.keys(pattern);
        } catch (Exception e) {
            log.error("Failed to get keys for pattern: {}", pattern, e);
            return List.of();
        }
    }
    
    /**
     * Clear all cache
     *
     * @return Whether clearing was successful
     */
    public boolean clear() {
        try {
            redisTemplate.getConnectionFactory().getConnection().flushDb();
            log.info("All cache cleared");
            return true;
        } catch (Exception e) {
            log.error("Failed to clear cache", e);
            return false;
        }
    }
}