package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;

/**
 * 用户消息动作链在中心服全局 actor 线程内的窄接口：命令只依赖本接口，SHALL NOT 直接依赖进程级编排服务。
 */
public interface UserMessageOwnerSink {

    /** 在 owner 线程内承接原 handle 主体（含服务调用、组包与日志）。 */
    void handleInOwnerThread(Long playerId, Object message, ChannelHandlerContext ctx);
}
