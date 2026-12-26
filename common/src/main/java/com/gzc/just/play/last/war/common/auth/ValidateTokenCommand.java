package com.gzc.just.play.last.war.common.auth;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 令牌校验命令：owner 线程内读取结果后经窄回调发布不可变布尔值。 */
public class ValidateTokenCommand implements ProcessGlobalCommand {

    private final InMemoryTokenStateSink sink;

    private final String username;

    private final String token;

    private final long sessionId;

    private final long refreshExpireAt;

    private final Consumer<Boolean> result;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param username 用户名
     * @param token 待校验令牌
     * @param sessionId 会话 ID
     * @param refreshExpireAt 校验通过后刷新的过期时间戳（毫秒）
     * @param result 校验结果回调
     */
    public ValidateTokenCommand(InMemoryTokenStateSink sink, String username, String token, long sessionId,
        long refreshExpireAt, Consumer<Boolean> result) {
        this.sink = sink;
        this.username = username;
        this.token = token;
        this.sessionId = sessionId;
        this.refreshExpireAt = refreshExpireAt;
        this.result = result;
    }

    @Override
    public void execute() {
        result.accept(sink.validateInOwnerThread(username, token, sessionId, refreshExpireAt));
    }
}
