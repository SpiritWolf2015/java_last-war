package com.gzc.just.play.last.war.centralserver.cache;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.user.model.User;

@Component
@Profile("prod")
public class RedisStatusCache implements StatusCache {

    private final RedisTemplate<String, Object> redisTemplate;

    private static final String KEY_PREFIX = "user:status:";

    private static final long EXPIRE_HOURS = 24;

    public RedisStatusCache(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    private String getKey(Long id) {
        return KEY_PREFIX + id;
    }

    @Override
    public void put(User user) {
        if (user != null && user.getUserId() != null) {
            redisTemplate.opsForValue().set(getKey(user.getUserId()), user, EXPIRE_HOURS, TimeUnit.HOURS);
        }
    }

    @Override
    public Optional<User> get(Long id) {
        Object obj = redisTemplate.opsForValue().get(getKey(id));
        if (obj instanceof User) {
            return Optional.of((User) obj);
        }
        return Optional.empty();
    }

    @Override
    public void evict(Long id) {
        redisTemplate.delete(getKey(id));
    }
}
