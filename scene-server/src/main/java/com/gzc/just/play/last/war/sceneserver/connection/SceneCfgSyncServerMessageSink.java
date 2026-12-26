package com.gzc.just.play.last.war.sceneserver.connection;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;

/**
 * CS→SS 配置同步消息动作链在场景服进程全局 actor 线程内的窄接口：命令只依赖本接口，
 * SHALL NOT 直接依赖进程级编排服务。
 */
public interface SceneCfgSyncServerMessageSink {

    /** 在 owner 线程内承接原 onServerMessage 主体（含归属判定后的分发与日志）。 */
    void onServerMessageInOwnerThread(ConnectionServerType sourceType, int messageId,
        byte[] messageData, ChannelHandlerContext ctx);
}
