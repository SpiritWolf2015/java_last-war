package com.gzc.just.play.last.war.common.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.stereotype.Service;

/**
 * Redis-backed implementation that allows independent micro-services to share
 * Gate login tokens via a centralized data store.
 */
@Service("redisGateTokenService")
@Primary
@ConditionalOnBean(StringRedisTemplate.class)
@SuppressWarnings({"null", "unchecked"})
public class RedisGateTokenService implements GateTokenService {

    private static final Logger log = LoggerFactory.getLogger(RedisGateTokenService.class);
    private static final String FIELD_TOKEN = "token";
    private static final String FIELD_SESSION = "sessionId";
    private static final String FIELD_UPDATED_AT = "updatedAt";

    private final StringRedisTemplate redisTemplate;
    private final Duration defaultTtl;

    public RedisGateTokenService(StringRedisTemplate redisTemplate,
                                 @Value("${gate.token.ttl-seconds:60}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.defaultTtl = Duration.ofSeconds(Math.max(ttlSeconds, 10));
    }

    @Override
    public void storeToken(String username, String token, Duration ttl) {
        Duration effectiveTtl = ttl == null ? defaultTtl : ttl;
        HashOperations<String, Object, Object> ops = redisTemplate.opsForHash();
        String key = tokenKey(username);
        ops.put(key, FIELD_TOKEN, token);
        ops.put(key, FIELD_SESSION, "");
        ops.put(key, FIELD_UPDATED_AT, String.valueOf(Instant.now().toEpochMilli()));
        redisTemplate.expire(key, effectiveTtl);
        log.debug("Stored gate token for user {} ttl={}s", username, effectiveTtl.getSeconds());
    }

    @Override
    public boolean validateAndBindSession(String username, String token, long sessionId) {
        HashOperations<String, Object, Object> ops = redisTemplate.opsForHash();
        String key = tokenKey(username);
        Object storedValue = ops.get(key, FIELD_TOKEN);
        if (!(storedValue instanceof String stored) || !stored.equals(token)) {
            log.warn("Token validation failed for user {} session {}", username, sessionId);
            return false;
        }
        Long expireSeconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        long ttlSeconds = expireSeconds != null && expireSeconds > 0 ? expireSeconds : defaultTtl.getSeconds();
        ops.put(key, FIELD_SESSION, String.valueOf(sessionId));
        ops.put(key, FIELD_UPDATED_AT, String.valueOf(Instant.now().toEpochMilli()));
        redisTemplate.opsForValue().set(sessionKey(sessionId), username, ttlSeconds, TimeUnit.SECONDS);
        log.debug("Token validation success for user {} session {} ttl={}s", username, sessionId, ttlSeconds);
        return true;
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
                ops.put(key, FIELD_SESSION, "");
                ops.put(key, FIELD_UPDATED_AT, String.valueOf(Instant.now().toEpochMilli()));
            }
            log.debug("Released gate token binding for session {} (user {})", sessionId, username);
        }
    }

    @Override
    public void invalidateToken(String username) {
        redisTemplate.delete(tokenKey(username));
        log.debug("Invalidated gate token for user {}", username);
    }

    private String tokenKey(String username) {
        return "lastwar:gate:token:" + username;
    }

    private String sessionKey(long sessionId) {
        return "lastwar:gate:session:" + sessionId;
    }
}
