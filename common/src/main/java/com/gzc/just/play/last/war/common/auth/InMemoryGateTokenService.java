package com.gzc.just.play.last.war.common.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * Fallback implementation that keeps tokens locally when Redis is unavailable. This
 * is primarily useful for unit tests or single-process demo environments.
 */
@Component
@ConditionalOnMissingBean(GateTokenService.class)
public class InMemoryGateTokenService implements GateTokenService {

    private static final Logger log = LoggerFactory.getLogger(InMemoryGateTokenService.class);

    private final Duration defaultTtl;

    private final ConcurrentHashMap<String, TokenEntry> tokensByUser = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, String> usernamesBySession = new ConcurrentHashMap<>();

    public InMemoryGateTokenService(@Value("${gate.token.ttl-seconds:60}") long ttlSeconds) {
        this.defaultTtl = Duration.ofSeconds(Math.max(ttlSeconds, 10));
        log.warn("Using in-memory GateTokenService. Use Redis in production deployments.");
    }

    @Override
    public void storeToken(String username, String token, Duration ttl) {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(token, "token");
        Duration effectiveTtl = ttl == null ? defaultTtl : ttl;
        TokenEntry entry = new TokenEntry(token, Instant.now().plus(effectiveTtl).toEpochMilli());
        tokensByUser.put(username, entry);
        log.debug("Stored in-memory gate token for {}", username);
    }

    @Override
    public boolean validateAndBindSession(String username, String token, long sessionId) {
        TokenEntry entry = tokensByUser.get(username);
        if (entry == null || entry.isExpired() || !entry.token.equals(token)) {
            return false;
        }
        entry.expireAt = Instant.now().plus(defaultTtl).toEpochMilli();
        usernamesBySession.put(sessionId, username);
        return true;
    }

    @Override
    public void releaseSession(long sessionId) {
        String username = usernamesBySession.remove(sessionId);
        if (username != null) {
            TokenEntry entry = tokensByUser.get(username);
            if (entry != null) {
                entry.expireAt = Instant.now().plus(defaultTtl).toEpochMilli();
            }
        }
    }

    @Override
    public void invalidateToken(String username) {
        tokensByUser.remove(username);
    }

    private static final class TokenEntry {
        private final String token;
        private long expireAt;

        private TokenEntry(String token, long expireAt) {
            this.token = token;
            this.expireAt = expireAt;
        }

        private boolean isExpired() {
            return Instant.now().toEpochMilli() > expireAt;
        }
    }
}
