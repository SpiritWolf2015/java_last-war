package com.gzc.just.play.last.war.common.connection;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** 每个对端服务器的连接状态机运行态（成员包级可见，供宿主访问）。 */
public final class ConnectionFsm {
    final AtomicReference<ConnectionState> state = new AtomicReference<>(ConnectionState.UNCONFIGURED);

    final AtomicInteger failures = new AtomicInteger(0);

    /** 对端配置：服务发现刷新线程写、连接线程读，属跨线程发布，保留 volatile。 */
    volatile ServerConfig config;

    /** 重连/退避任务句柄：调度线程写、连接线程读，属跨线程发布，保留 volatile。 */
    volatile ScheduledFuture<?> scheduled;

    ConnectionState getState() {
        return state.get();
    }
}
