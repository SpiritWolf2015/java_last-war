package com.gzc.just.play.last.war.common.auth;

import java.time.Duration;
import java.util.function.Consumer;

/**
 * Gate 登录临时令牌的共享服务抽象：balance-server 负责签发令牌，
 * gate-server 在客户端连入时校验令牌。因为每个服务器都是独立进程，
 * 实现必须是多进程安全的。
 */
public interface GateTokenService {

    /**
     * 保存为指定用户名新生成的令牌。实现应当覆盖该用户名已有的令牌，并开启/刷新 TTL 窗口。
     */
    void storeToken(String username, String token, Duration ttl);

    /**
     * 校验传入的令牌是否与用户名下保存的值一致，并把令牌绑定到给定的 Netty session id。
     * 结果由实现经回调发布：状态位于单 owner 命令通道时 SHALL NOT 同步返回。
     *
     * @param username 用户名
     * @param token 待校验令牌
     * @param sessionId Netty 会话 ID
     * @param result 校验结果回调，校验通过且会话绑定生效时收到 {@code true}
     */
    void validateAndBindSession(String username, String token, long sessionId, Consumer<Boolean> result);

    /**
     * 释放指定 Netty 会话上的令牌/会话关联。gate 连接关闭时调用，
     * 以便用户在剩余 TTL 窗口内用同一个令牌重连。
     */
    void releaseSession(long sessionId);

    /**
     * 强制作废某个用户名的令牌（例如登录成功后，或 balance-server 想清掉未使用的令牌时）。
     */
    void invalidateToken(String username);
}
