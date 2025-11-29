package com.gzc.just.play.last.war.centralserver.cache;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.character.model.Character;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 缓存管理器
 * 集成Redis缓存，替代部分C++的缓存机制
 */
@Component("central-cacheManager")
@ConditionalOnClass(RedisConnectionFactory.class)
@ConditionalOnBean(RedisTemplate.class)
@ConditionalOnProperty(name = "allinone.enable-redis", havingValue = "true", matchIfMissing = true)
public class CacheManager {
    private static final Logger logger = LoggerFactory.getLogger(CacheManager.class);
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    // 缓存过期时间（单位：分钟）
    private static final long USER_CACHE_EXPIRE = 30;
    private static final long CHARACTER_CACHE_EXPIRE = 30;
    private static final long SESSION_CACHE_EXPIRE = 60;
    
    /**
     * 缓存用户信息
     */
    public void cacheUser(User user) {
        try {
            String key = "user:" + user.getUserId();
            redisTemplate.opsForValue().set(key, user, USER_CACHE_EXPIRE, TimeUnit.MINUTES);
            logger.debug("User cached: {}", key);
        } catch (Exception e) {
            logger.error("Failed to cache user", e);
        }
    }
    
    /**
     * 获取缓存的用户信息
     */
    public User getUserFromCache(Long userId) {
        try {
            String key = "user:" + userId;
            Object obj = redisTemplate.opsForValue().get(key);
            if (obj instanceof User) {
                logger.debug("User retrieved from cache: {}", key);
                return (User) obj;
            }
        } catch (Exception e) {
            logger.error("Failed to retrieve user from cache", e);
        }
        return null;
    }
    
    /**
     * 删除缓存的用户信息
     */
    public void removeUserFromCache(Long userId) {
        try {
            String key = "user:" + userId;
            redisTemplate.delete(key);
            logger.debug("User removed from cache: {}", key);
        } catch (Exception e) {
            logger.error("Failed to remove user from cache", e);
        }
    }
    
    /**
     * 缓存角色信息
     */
    public void cacheCharacter(Character character) {
        try {
            String key = "character:" + character.getCharacterId();
            redisTemplate.opsForValue().set(key, character, CHARACTER_CACHE_EXPIRE, TimeUnit.MINUTES);
            logger.debug("Character cached: {}", key);
        } catch (Exception e) {
            logger.error("Failed to cache character", e);
        }
    }
    
    /**
     * 获取缓存的角色信息
     */
    public Character getCharacterFromCache(Long characterId) {
        try {
            String key = "character:" + characterId;
            Object obj = redisTemplate.opsForValue().get(key);
            if (obj instanceof Character) {
                logger.debug("Character retrieved from cache: {}", key);
                return (Character) obj;
            }
        } catch (Exception e) {
            logger.error("Failed to retrieve character from cache", e);
        }
        return null;
    }
    
    /**
     * 删除缓存的角色信息
     */
    public void removeCharacterFromCache(Long characterId) {
        try {
            String key = "character:" + characterId;
            redisTemplate.delete(key);
            logger.debug("Character removed from cache: {}", key);
        } catch (Exception e) {
            logger.error("Failed to remove character from cache", e);
        }
    }
    
    /**
     * 缓存用户会话
     */
    public void cacheUserSession(Long userId, String sessionId) {
        try {
            String key = "session:" + userId;
            redisTemplate.opsForValue().set(key, sessionId, SESSION_CACHE_EXPIRE, TimeUnit.MINUTES);
            logger.debug("Session cached: {}", key);
        } catch (Exception e) {
            logger.error("Failed to cache session", e);
        }
    }
    
    /**
     * 获取缓存的用户会话
     */
    public String getUserSessionFromCache(Long userId) {
        try {
            String key = "session:" + userId;
            Object obj = redisTemplate.opsForValue().get(key);
            if (obj instanceof String) {
                logger.debug("Session retrieved from cache: {}", key);
                return (String) obj;
            }
        } catch (Exception e) {
            logger.error("Failed to retrieve session from cache", e);
        }
        return null;
    }
    
    /**
     * 删除缓存的用户会话
     */
    public void removeUserSessionFromCache(Long userId) {
        try {
            String key = "session:" + userId;
            redisTemplate.delete(key);
            logger.debug("Session removed from cache: {}", key);
        } catch (Exception e) {
            logger.error("Failed to remove session from cache", e);
        }
    }
    
    /**
     * 增加计数器
     */
    public long incrementCounter(String counterKey) {
        try {
            return redisTemplate.opsForValue().increment(counterKey);
        } catch (Exception e) {
            logger.error("Failed to increment counter: {}", counterKey, e);
            return -1;
        }
    }
    
    /**
     * 获取计数器
     */
    public Long getCounter(String counterKey) {
        try {
            Object obj = redisTemplate.opsForValue().get(counterKey);
            if (obj != null) {
                return Long.parseLong(obj.toString());
            }
        } catch (Exception e) {
            logger.error("Failed to get counter: {}", counterKey, e);
        }
        return 0L;
    }
    
    /**
     * 清空所有缓存
     */
    public void clearAllCache() {
        try {
            redisTemplate.getConnectionFactory().getConnection().flushAll();
            logger.info("All cache cleared");
        } catch (Exception e) {
            logger.error("Failed to clear all cache", e);
        }
    }
}
