package com.gzc.just.play.last.war.common.auth;

/**
 * 内存令牌状态在单 owner 线程内的窄接口：命令只依赖本接口，SHALL NOT 以字段持有进程级状态对象。
 */
public interface InMemoryTokenStateSink {

    /** 在 owner 线程内存放新令牌并刷新 TTL 窗口。 */
    void storeTokenInOwnerThread(String username, String token, long expireAt);

    /** 在 owner 线程内校验令牌并绑定会话。 */
    boolean validateInOwnerThread(String username, String token, long sessionId, long refreshExpireAt);

    /** 在 owner 线程内释放会话绑定并延长 TTL 窗口。 */
    void releaseSessionInOwnerThread(long sessionId, long refreshExpireAt);

    /** 在 owner 线程内强制作废令牌。 */
    void invalidateTokenInOwnerThread(String username);
}
