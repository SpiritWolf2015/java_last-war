package com.gzc.just.play.last.war.balanceserver.handler;

import io.netty.channel.ChannelHandlerContext;

/**
 * HealthCheck 动作链在进程全局 actor 线程内的窄接口：命令只依赖本接口，SHALL NOT 直接依赖进程级编排服务。
 */
public interface HealthCheckOwnerSink {

    /** 在 owner 线程内承接原 handle 主体（含容器读写、组包与日志）。 */
    void handleHealthCheckInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception;
}
