package com.gzc.just.play.last.war.common.compat;

/** Redis 连接句柄（无 Spring 依赖的自有等价类型，内存实现）。 */
public interface RedisConnection {

    /** 清空当前库。 */
    void flushDb();

    /** 清空全部库。 */
    void flushAll();
}
