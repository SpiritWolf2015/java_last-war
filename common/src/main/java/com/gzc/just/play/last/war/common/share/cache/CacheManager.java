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
 * 缓存管理器
 * 提供 Redis 缓存操作，支持常用缓存功能
 */
@Component("redisCacheManager")
@ConditionalOnClass(RedisConnectionFactory.class)
@ConditionalOnProperty(name = "allinone.enable-redis", havingValue = "true", matchIfMissing = true)
public class CacheManager {

    private static final Logger log = LoggerFactory.getLogger(CacheManager.class);

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    
    // 默认过期时间（秒）
    private static final long DEFAULT_EXPIRE = 3600; // 1 小时
    
    @Autowired(required = false)
    public CacheManager(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }
    
    /**
     * 设置缓存
     *
     * @param key 缓存键
     * @param value 缓存值
     */
    public void set(String key, Object value) {
        set(key, value, DEFAULT_EXPIRE);
    }
    
    /**
     * 设置缓存（带过期时间）
     *
     * @param key 缓存键
     * @param value 缓存值
     * @param expire 过期时间（秒）
     */
    public void set(String key, Object value, long expire) {
        try {
            if (value == null) {
                redisTemplate.delete(key);
                return;
            }
            
            // 转换为 JSON 字符串
            String jsonValue = objectMapper.writeValueAsString(value);
            
            // 存入 Redis
            redisTemplate.opsForValue().set(key, jsonValue, expire, TimeUnit.SECONDS);
            
            log.debug("Cache set: key={}, expire={}s", key, expire);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize value for key: {}", key, e);
        } catch (Exception e) {
            log.error("Failed to set cache for key: {}", key, e);
        }
    }
    
    /**
     * 获取缓存
     *
     * @param key 缓存键
     * @param clazz 目标类型
     * @return 缓存值
     */
    public <T> T get(String key, Class<T> clazz) {
        try {
            String jsonValue = (String) redisTemplate.opsForValue().get(key);
            
            if (jsonValue == null) {
                return null;
            }
            
            // 从 JSON 字符串解析
            T value = objectMapper.readValue(jsonValue, clazz);
            
            log.debug("Cache hit: key={}", key);
            return value;
        } catch (Exception e) {
            log.error("Failed to get cache for key: {}", key, e);
            return null;
        }
    }
    
    /**
     * 获取缓存（带默认值）
     *
     * @param key 缓存键
     * @param clazz 目标类型
     * @param defaultValue 取不到时返回的默认值
     * @return 缓存值
     */
    public <T> T get(String key, Class<T> clazz, T defaultValue) {
        T value = get(key, clazz);
        return value != null ? value : defaultValue;
    }
    
    /**
     * 获取缓存（不存在时计算并回填）
     *
     * @param key 缓存键
     * @param clazz 目标类型
     * @param supplier 缓存缺失时的取值供给器
     * @return 缓存值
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
     * 删除缓存
     *
     * @param key 缓存键
     * @return 是否删除成功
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
     * 批量删除缓存
     *
     * @param keys 缓存键集合
     * @return 成功删除的键数量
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
     * 判断缓存是否存在
     *
     * @param key 缓存键
     * @return 缓存是否存在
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
     * 设置缓存过期时间
     *
     * @param key 缓存键
     * @param expire 过期时间（秒）
     * @return 是否设置成功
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
     * 获取缓存剩余过期时间
     *
     * @param key 缓存键
     * @return 剩余时间（秒）；未设置过期时间返回 -1，键不存在返回 -2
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
     * 递增数值型缓存值
     *
     * @param key 缓存键
     * @param delta 增量
     * @return 递增后的值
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
     * 获取匹配指定模式的所有键
     *
     * @param pattern 键匹配模式
     * @return 匹配的键集合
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
     * 清空所有缓存
     *
     * @return 是否清空成功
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