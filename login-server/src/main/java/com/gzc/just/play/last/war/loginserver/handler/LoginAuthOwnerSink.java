package com.gzc.just.play.last.war.loginserver.handler;

import io.netty.channel.ChannelHandlerContext;

/**
 * 登录服认证动作链在进程全局 actor 线程内的窄接口：命令只依赖本接口，SHALL NOT 直接依赖进程级编排服务。
 */
public interface LoginAuthOwnerSink {

    /** 在 owner 线程内承接原 handle 主体（含 AuthService 调用、组包与日志）。 */
    void handleInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception;
}
