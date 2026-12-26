package com.gzc.just.play.last.war.common.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.compat.HashOperations;
import com.gzc.just.play.last.war.common.compat.StringRedisTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
/**
 * 基于 Redis 的实现，让各自独立的微服务通过集中存储共享 Gate 登录令牌。
 */
@SuppressWarnings({"null", "unchecked"})
public class RedisGateTokenService implements GateTokenService, ProcessService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RedisGateTokenService.class);

    private final StringRedisTemplate redisTemplate;

    private final Duration defaultTtl;

    public RedisGateTokenService(StringRedisTemplate redisTemplate,
         long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.defaultTtl = Duration.ofSeconds(Math.max(ttlSeconds, 10));
    }

    @Override
    public void storeToken(String username, String token, Duration ttl) {
        Duration effectiveTtl = ttl == null ? defaultTtl : ttl;
        HashOperations<String, Object, Object> ops = redisTemplate.opsForHash();
        String key = tokenKey(username);
        ops.put(key, GateTokenConsts.FIELD_TOKEN, token);
        ops.put(key, GateTokenConsts.FIELD_SESSION, "");
        ops.put(key, GateTokenConsts.FIELD_UPDATED_AT, String.valueOf(Instant.now().toEpochMilli()));
        redisTemplate.expire(key, effectiveTtl);
        LOGGER.debug("Stored gate token for user {} ttl={}s", username, effectiveTtl.getSeconds());
    }

    @Override
    public void validateAndBindSession(String username, String token, long sessionId, Consumer<Boolean> result) {
        HashOperations<String, Object, Object> ops = redisTemplate.opsForHash();
        String key = tokenKey(username);
        Object storedValue = ops.get(key, GateTokenConsts.FIELD_TOKEN);
        if (!(storedValue instanceof String stored) || !stored.equals(token)) {
            LOGGER.warn("Token validation failed for user {} session {}", username, sessionId);
            result.accept(false);
            return;
        }
        Long expireSeconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        long ttlSeconds = expireSeconds != null && expireSeconds > 0 ? expireSeconds : defaultTtl.getSeconds();
        ops.put(key, GateTokenConsts.FIELD_SESSION, String.valueOf(sessionId));
        ops.put(key, GateTokenConsts.FIELD_UPDATED_AT, String.valueOf(Instant.now().toEpochMilli()));
        redisTemplate.opsForValue().set(sessionKey(sessionId), username, ttlSeconds, TimeUnit.SECONDS);
        LOGGER.debug("Token validation success for user {} session {} ttl={}s", username, sessionId, ttlSeconds);
        result.accept(true);
    }

    @Override
    public void releaseSession(long sessionId) {
        String sessionKey = sessionKey(sessionId);
        String username = redisTemplate.opsForValue().get(sessionKey);
        if (username != null) {
            redisTemplate.delete(sessionKey);
            String key = tokenKey(username);
            if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
                HashOperations<String, Object, Object> ops = redisTemplate.opsForHash();
                ops.put(key, GateTokenConsts.FIELD_SESSION, "");
                ops.put(key, GateTokenConsts.FIELD_UPDATED_AT, String.valueOf(Instant.now().toEpochMilli()));
            }
            LOGGER.debug("Released gate token binding for session {} (user {})", sessionId, username);
        }
    }

    @Override
    public void invalidateToken(String username) {
        redisTemplate.delete(tokenKey(username));
        LOGGER.debug("Invalidated gate token for user {}", username);
    }

    private String tokenKey(String username) {
        return "lastwar:gate:token:" + username;
    }

    private String sessionKey(long sessionId) {
        return "lastwar:gate:session:" + sessionId;
    }
}
