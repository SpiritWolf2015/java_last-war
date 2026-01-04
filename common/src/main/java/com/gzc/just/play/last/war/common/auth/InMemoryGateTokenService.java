package com.gzc.just.play.last.war.common.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Fallback implementation that keeps tokens locally when Redis is unavailable. This
 * is primarily useful for unit tests or single-process demo environments.
 * When Redis is available, RedisGateTokenService (marked @Primary) will be preferred.
 */
@Component("inMemoryGateTokenService")
public class InMemoryGateTokenService implements GateTokenService {

    private static final Logger log = LoggerFactory.getLogger(InMemoryGateTokenService.class);

    private final Duration defaultTtl;

    /**
     * all-in-one/单测环境可能会启动多个 Spring ApplicationContext（不同模块各自一套 Bean）。
     * 为了保证 Balance 生成的 token 能被 Gate 校验，这里用 JVM 级静态存储共享。
     * 生产/多进程请使用 RedisGateTokenService（@Primary）。
     */
    private static final ConcurrentHashMap<String, TokenEntry> tokensByUser = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, String> usernamesBySession = new ConcurrentHashMap<>();

    public InMemoryGateTokenService(@Value("${gate.token.ttl-seconds:60}") long ttlSeconds) {
        this.defaultTtl = Duration.ofSeconds(Math.max(ttlSeconds, 10));
        log.warn("Using in-memory GateTokenService. Use Redis in production deployments.");
    }

    @Override
    public void storeToken(String username, String token, Duration ttl) {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(token, "token");
        Duration effectiveTtl = ttl == null ? defaultTtl : ttl;
        long expireAt = Instant.now().plus(effectiveTtl).toEpochMilli();

        tokensByUser.compute(username, (k, existing) -> {
            if (existing == null) {
                return TokenEntry.withCurrent(token, expireAt);
            }
            // 允许同一用户短时间内多次发 token（例如机器人重复触发登录流程），保留上一个 token 作为兼容窗口。
            existing.rotateIfNeeded(token, expireAt);
            return existing;
        });

        log.debug("Stored in-memory gate token for {}", username);
    }

    @Override
    public boolean validateAndBindSession(String username, String token, long sessionId) {
        TokenEntry entry = tokensByUser.get(username);
        if (entry == null) {
            return false;
        }

        boolean ok = entry.matchesAndRefresh(token, Instant.now().plus(defaultTtl).toEpochMilli());
        if (!ok) {
            return false;
        }

        usernamesBySession.put(sessionId, username);
        return true;
    }

    @Override
    public void releaseSession(long sessionId) {
        String username = usernamesBySession.remove(sessionId);
        if (username != null) {
            TokenEntry entry = tokensByUser.get(username);
            if (entry != null) {
                // 延长有效期，避免短线重连立刻失效
                entry.refreshBoth(Instant.now().plus(defaultTtl).toEpochMilli());
            }
        }
    }

    @Override
    public void invalidateToken(String username) {
        tokensByUser.remove(username);
    }

    private static final class TokenEntry {
        private String token;
        private long expireAt;

        private String prevToken;
        private long prevExpireAt;

        private static TokenEntry withCurrent(String token, long expireAt) {
            TokenEntry entry = new TokenEntry();
            entry.token = token;
            entry.expireAt = expireAt;
            return entry;
        }

        private void rotateIfNeeded(String newToken, long newExpireAt) {
            if (newToken == null || newToken.isBlank()) {
                return;
            }
            if (token != null && !isExpired(expireAt) && !token.equals(newToken)) {
                prevToken = token;
                prevExpireAt = expireAt;
            }
            token = newToken;
            expireAt = newExpireAt;
        }

        private boolean matchesAndRefresh(String incomingToken, long refreshExpireAt) {
            if (incomingToken == null) {
                return false;
            }
            if (token != null && token.equals(incomingToken) && !isExpired(expireAt)) {
                expireAt = refreshExpireAt;
                return true;
            }
            if (prevToken != null && prevToken.equals(incomingToken) && !isExpired(prevExpireAt)) {
                prevExpireAt = refreshExpireAt;
                return true;
            }
            return false;
        }

        private void refreshBoth(long refreshExpireAt) {
            if (token != null && !isExpired(expireAt)) {
                expireAt = refreshExpireAt;
            }
            if (prevToken != null && !isExpired(prevExpireAt)) {
                prevExpireAt = refreshExpireAt;
            }
        }

        private static boolean isExpired(long expireAt) {
            return Instant.now().toEpochMilli() > expireAt;
        }
    }
}
