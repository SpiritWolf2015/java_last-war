package com.gzc.just.play.last.war.common.auth;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 令牌作废命令：把外部线程上的删除操作收口到令牌状态 owner 线程。 */
public class InvalidateTokenCommand implements ProcessGlobalCommand {

    private final InMemoryTokenStateSink sink;

    private final String username;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param username 用户名
     */
    public InvalidateTokenCommand(InMemoryTokenStateSink sink, String username) {
        this.sink = sink;
        this.username = username;
    }

    @Override
    public void execute() {
        sink.invalidateTokenInOwnerThread(username);
    }
}
