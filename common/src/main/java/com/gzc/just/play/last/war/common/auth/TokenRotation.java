package com.gzc.just.play.last.war.common.auth;

import java.util.function.BiFunction;

/** 令牌轮换函数：ConcurrentHashMap.compute 的具名 BiFunction，替代 lambda。 */
public class TokenRotation implements BiFunction<String, TokenEntry, TokenEntry> {

    private final String token;

    private final long expireAt;

    /**
     * 构造轮换函数。
     *
     * @param token 新令牌
     * @param expireAt 新过期时间
     */
    public TokenRotation(String token, long expireAt) {
        this.token = token;
        this.expireAt = expireAt;
    }

    @Override
    public TokenEntry apply(String key, TokenEntry existing) {
        if (existing == null) {
            return TokenEntry.withCurrent(token, expireAt);
        }
        // 允许同一用户短时间内多次发 token，保留上一个 token 作为兼容窗口。
        existing.rotateIfNeeded(token, expireAt);
        return existing;
    }
}
