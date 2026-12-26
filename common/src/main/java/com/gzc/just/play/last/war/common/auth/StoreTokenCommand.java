package com.gzc.just.play.last.war.common.auth;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 令牌签发命令：把 Balance 线程上的写操作收口到令牌状态 owner 线程。 */
public class StoreTokenCommand implements ProcessGlobalCommand {

    private final InMemoryTokenStateSink sink;

    private final String username;

    private final String token;

    private final long expireAt;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param username 用户名
     * @param token 新令牌
     * @param expireAt 过期时间戳（毫秒）
     */
    public StoreTokenCommand(InMemoryTokenStateSink sink, String username, String token, long expireAt) {
        this.sink = sink;
        this.username = username;
        this.token = token;
        this.expireAt = expireAt;
    }

    @Override
    public void execute() {
        sink.storeTokenInOwnerThread(username, token, expireAt);
    }
}
