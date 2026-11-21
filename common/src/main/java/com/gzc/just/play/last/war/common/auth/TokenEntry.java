package com.gzc.just.play.last.war.common.auth;

import java.time.Instant;

/** 内存令牌条目：保存当前与上一个令牌及其过期时间。 */
public final class TokenEntry {

    String token;

    long expireAt;

    String prevToken;

    long prevExpireAt;

    static TokenEntry withCurrent(String token, long expireAt) {
        TokenEntry entry = new TokenEntry();
        entry.token = token;
        entry.expireAt = expireAt;
        return entry;
    }

    void rotateIfNeeded(String newToken, long newExpireAt) {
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

    boolean matchesAndRefresh(String incomingToken, long refreshExpireAt) {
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

    void refreshBoth(long refreshExpireAt) {
        if (token != null && !isExpired(expireAt)) {
            expireAt = refreshExpireAt;
        }
        if (prevToken != null && !isExpired(prevExpireAt)) {
            prevExpireAt = refreshExpireAt;
        }
    }

    static boolean isExpired(long expireAt) {
        return Instant.now().toEpochMilli() > expireAt;
    }
}
