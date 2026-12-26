package com.gzc.just.play.last.war.common.auth;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 会话释放命令：把 Gate 连接关闭线程上的写操作收口到令牌状态 owner 线程。 */
public class ReleaseSessionCommand implements ProcessGlobalCommand {

    private final InMemoryTokenStateSink sink;

    private final long sessionId;

    private final long refreshExpireAt;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param sessionId 会话 ID
     * @param refreshExpireAt 释放时刷新的过期时间戳（毫秒）
     */
    public ReleaseSessionCommand(InMemoryTokenStateSink sink, long sessionId, long refreshExpireAt) {
        this.sink = sink;
        this.sessionId = sessionId;
        this.refreshExpireAt = refreshExpireAt;
    }

    @Override
    public void execute() {
        sink.releaseSessionInOwnerThread(sessionId, refreshExpireAt);
    }
}
