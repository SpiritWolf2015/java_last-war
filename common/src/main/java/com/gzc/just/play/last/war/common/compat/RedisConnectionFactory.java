package com.gzc.just.play.last.war.common.compat;

/** Redis 连接工厂（无 Spring 依赖的自有等价类型，内存实现）。 */
public interface RedisConnectionFactory {

    /** @return 连接句柄 */
    RedisConnection getConnection();
}
