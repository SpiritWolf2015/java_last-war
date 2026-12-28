package com.gzc.just.play.last.war.common.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * Redis 不可用时的兜底实现，把令牌保存在本地。主要用于单元测试或单进程演示环境。
 * 令牌服务实现由装配入口按部署形态注入，多进程部署 SHALL 使用共享存储实现。
 *
 * <p>all-in-one / 单测环境同一 JVM 内 Balance 签发令牌、Gate 校验令牌，属真实多 owner。
 * 两份静态状态由唯一 {@code vt-gate-token-state-} 命令通道线程串行读写：所有入口只投递具名命令，
 * 校验结果按 D3 经窄 {@code Consumer<Boolean>} 回调发布，SHALL NOT 用并发容器压住越界写入。
 */
@Singleton
public class InMemoryGateTokenService implements GateTokenService, ProcessService, InMemoryTokenStateSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(InMemoryGateTokenService.class);

    /** JVM 级静态状态，仅在 {@link #STATE_CHANNEL} 的 owner 线程内读写。 */
    private static final Map<String, TokenEntry> TOKENS_BY_USER = new HashMap<>();

    private static final Map<Long, String> USERNAMES_BY_SESSION = new HashMap<>();

    /** 唯一的令牌状态 owner 命令通道；类初始化期一次性发布，SHALL NOT 手写 getInstance 单例。 */
    private static final ProcessStateChannel STATE_CHANNEL = new ProcessGlobalActorRuntime("gate-token-state");

    private Duration defaultTtl;

    /** 由图构造的默认实例，TTL 由装配入口经 configureTtl 注入。 */
    @Inject
    public InMemoryGateTokenService() {
        STATE_CHANNEL.start();
        LOGGER.warn("Using in-memory GateTokenService. Use Redis in production deployments.");
    }

    /**
     * 显式注入令牌默认有效期，由装配入口调用。
     *
     * @param ttlSeconds 令牌默认有效期（秒）
     */
    public void configureTtl(long ttlSeconds) {
        this.defaultTtl = Duration.ofSeconds(Math.max(ttlSeconds, 10));
    }

    @Override
    public void storeToken(String username, String token, Duration ttl) {
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(token, "token");
        Duration effectiveTtl = ttl == null ? defaultTtl : ttl;
        long expireAt = Instant.now().plus(effectiveTtl).toEpochMilli();
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：Balance 线程 → 令牌状态 owner 线程
        STATE_CHANNEL.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new StoreTokenCommand(this, username, token, expireAt));
    }

    @Override
    public void validateAndBindSession(String username, String token, long sessionId, Consumer<Boolean> result) {
        long refreshExpireAt = Instant.now().plus(defaultTtl).toEpochMilli();
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：Gate 会话线程 → 令牌状态 owner 线程
        STATE_CHANNEL.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ValidateTokenCommand(this, username, token, sessionId, refreshExpireAt, result));
    }

    @Override
    public void releaseSession(long sessionId) {
        long refreshExpireAt = Instant.now().plus(defaultTtl).toEpochMilli();
        STATE_CHANNEL.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ReleaseSessionCommand(this, sessionId, refreshExpireAt));
    }

    @Override
    public void invalidateToken(String username) {
        STATE_CHANNEL.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new InvalidateTokenCommand(this, username));
    }

    @Override
    public void storeTokenInOwnerThread(String username, String token, long expireAt) {
        TOKENS_BY_USER.compute(username, new TokenRotation(token, expireAt));
        LOGGER.debug("Stored in-memory gate token for {}", username);
    }

    @Override
    public boolean validateInOwnerThread(String username, String token, long sessionId, long refreshExpireAt) {
        TokenEntry entry = TOKENS_BY_USER.get(username);
        if (entry == null) {
            return false;
        }
        if (!entry.matchesAndRefresh(token, refreshExpireAt)) {
            return false;
        }
        USERNAMES_BY_SESSION.put(sessionId, username);
        return true;
    }

    @Override
    public void releaseSessionInOwnerThread(long sessionId, long refreshExpireAt) {
        String username = USERNAMES_BY_SESSION.remove(sessionId);
        if (username != null) {
            TokenEntry entry = TOKENS_BY_USER.get(username);
            if (entry != null) {
                // 延长有效期，避免短线重连立刻失效
                entry.refreshBoth(refreshExpireAt);
            }
        }
    }

    @Override
    public void invalidateTokenInOwnerThread(String username) {
        TOKENS_BY_USER.remove(username);
    }
}
