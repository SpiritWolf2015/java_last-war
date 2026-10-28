package com.gzc.just.play.last.war.common.share.distributed;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.ReturnType;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * 分布式锁
 * 基于 Redis 实现
 */
@Component
@ConditionalOnClass(RedisConnectionFactory.class)
@ConditionalOnProperty(name = "allinone.enable-redis", havingValue = "true", matchIfMissing = true)
public class DistributedLock {

    private static final Logger log = LoggerFactory.getLogger(DistributedLock.class);

    private final RedisTemplate<String, Object> redisTemplate;
    
    // 本地锁，用于减少对 Redis 的访问
    private final ReentrantLock localLock = new ReentrantLock();
    
    // 锁键前缀
    private static final String LOCK_PREFIX = "distributed_lock:";
    
    // 默认锁超时时间（秒）
    private static final long DEFAULT_LOCK_TIMEOUT = 30L; // 单位：秒
    
    @Autowired(required = false)
    public DistributedLock(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }
    
    /**
     * 获取锁
     *
     * @param lockKey 锁键
     * @return 锁值，释放锁时用于校验
     */
    public String lock(String lockKey) {
        return lock(lockKey, DEFAULT_LOCK_TIMEOUT);
    }
    
    /**
     * 获取锁
     *
     * @param lockKey 锁键
     * @param timeout 锁超时时间（秒）
     * @return 锁值，释放锁时用于校验
     */
    public String lock(String lockKey, long timeout) {
        String lockValue = UUID.randomUUID().toString();
        String redisKey = LOCK_PREFIX + lockKey;
        
        // 先尝试获取本地锁
        localLock.lock();
        try {
            // 尝试获取分布式锁
            Boolean locked = redisTemplate.opsForValue().setIfAbsent(redisKey, lockValue, timeout, TimeUnit.SECONDS);
            
            if (Boolean.TRUE.equals(locked)) {
                log.debug("Acquired distributed lock: {}", lockKey);
                return lockValue;
            }
            
            log.debug("Failed to acquire distributed lock: {}", lockKey);
            return null;
        } finally {
            localLock.unlock();
        }
    }
    
    /**
     * 释放锁
     *
     * @param lockKey 锁键
     * @param lockValue 锁值
     * @return 是否释放成功
     */
    public boolean unlock(String lockKey, String lockValue) {
        if (lockValue == null) {
            return false;
        }
        
        String redisKey = LOCK_PREFIX + lockKey;
        
        // 先尝试获取本地锁
        localLock.lock();
        try {
            // Lua 脚本保证原子性：先比对锁值，再删除
            String luaScript = "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                              "  return redis.call('del', KEYS[1]) " +
                              "else " +
                              "  return 0 " +
                              "end";
            
            Long result = redisTemplate.execute((RedisCallback<Long>) connection ->
                connection.eval(
                    luaScript.getBytes(),
                    ReturnType.INTEGER,
                    1,
                    redisKey.getBytes(),
                    lockValue.getBytes()
                )
            );
            
            boolean unlocked = result != null && result > 0;
            if (unlocked) {
                log.debug("Released distributed lock: {}", lockKey);
            } else {
                log.warn("Failed to release distributed lock: {} (value mismatch or expired)", lockKey);
            }
            
            return unlocked;
        } finally {
            localLock.unlock();
        }
    }
    
    /**
     * 尝试获取锁（非阻塞）
     *
     * @param lockKey 锁键
     * @return 是否获取成功
     */
    public boolean tryLock(String lockKey) {
        return tryLock(lockKey, DEFAULT_LOCK_TIMEOUT);
    }
    
    /**
     * 尝试获取锁（非阻塞）
     *
     * @param lockKey 锁键
     * @param timeout 锁超时时间（秒）
     * @return 是否获取成功
     */
    public boolean tryLock(String lockKey, long timeout) {
        String lockValue = lock(lockKey, timeout);
        return lockValue != null;
    }
    
    /**
     * 尝试获取锁（在指定时长内阻塞等待）
     *
     * @param lockKey 锁键
     * @param waitTime 等待时间（毫秒）
     * @param timeout 锁超时时间（秒）
     * @return 是否获取成功
     */
    public boolean tryLock(String lockKey, long waitTime, long timeout) {
        long endTime = System.currentTimeMillis() + waitTime;
        
        while (System.currentTimeMillis() < endTime) {
            if (tryLock(lockKey, timeout)) {
                return true;
            }
            
            try {
                Thread.sleep(100); // 短暂休眠，避免 CPU 占用过高
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        
        return false;
    }
    
    /**
     * 持锁执行操作
     *
     * @param lockKey 锁键
     * @param supplier 待执行的操作
     * @param <T> 返回类型
     * @return 操作结果
     */
    public <T> T executeWithLock(String lockKey, Supplier<T> supplier) {
        return executeWithLock(lockKey, DEFAULT_LOCK_TIMEOUT, supplier);
    }
    
    /**
     * 持锁执行操作
     *
     * @param lockKey 锁键
     * @param timeout 锁超时时间（秒）
     * @param supplier 待执行的操作
     * @param <T> 返回类型
     * @return 操作结果
     */
    public <T> T executeWithLock(String lockKey, long timeout, Supplier<T> supplier) {
        String lockValue = lock(lockKey, timeout);
        if (lockValue == null) {
            throw new RuntimeException("Failed to acquire lock: " + lockKey);
        }
        
        try {
            return supplier.get();
        } finally {
            unlock(lockKey, lockValue);
        }
    }
    
    /**
     * 判断锁是否存在
     *
     * @param lockKey 锁键
     * @return 锁是否存在
     */
    public boolean isLocked(String lockKey) {
        String redisKey = LOCK_PREFIX + lockKey;
        return Boolean.TRUE.equals(redisTemplate.hasKey(redisKey));
    }
    
    /**
     * 延长锁的有效期
     *
     * @param lockKey 锁键
     * @param lockValue 锁值
     * @param timeout 新的超时时间（秒）
     * @return 是否续期成功
     */
    public boolean renewLock(String lockKey, String lockValue, long timeout) {
        if (lockValue == null) {
            return false;
        }
        
        String redisKey = LOCK_PREFIX + lockKey;
        
        // Lua 脚本保证原子性：先比对锁值，再延长有效期
        String luaScript = "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                          "  return redis.call('expire', KEYS[1], ARGV[2]) " +
                          "else " +
                          "  return 0 " +
                          "end";
        
        Long result = redisTemplate.execute((RedisCallback<Long>) connection ->
            connection.eval(
                luaScript.getBytes(),
                ReturnType.INTEGER,
                1,
                redisKey.getBytes(),
                lockValue.getBytes(),
                String.valueOf(timeout).getBytes()
            )
        );
        
        boolean renewed = result != null && result > 0;
        if (renewed) {
            log.debug("Renewed distributed lock: {} for {} seconds", lockKey, timeout);
        } else {
            log.warn("Failed to renew distributed lock: {} (value mismatch or expired)", lockKey);
        }
        
        return renewed;
    }
}