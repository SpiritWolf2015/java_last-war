package com.gzc.just.play.last.war.common.handler;

import java.util.Map;

import io.netty.channel.ChannelHandlerContext;

/** 服务器会话框架状态在单 owner 线程内的窄接口：命令只依赖本接口，SHALL NOT 持有框架状态对象。 */
public interface ServerFrameworkStateSink {

    /** 在 owner 线程内创建并启动会话，返回会话 ID。 */
    long startSessionInOwnerThread(ChannelHandlerContext ctx);

    /** 在 owner 线程内停止会话并移除连接登记。 */
    void stopSessionInOwnerThread(long sessionId);

    /** 在 owner 线程内登记活跃连接上下文。 */
    void registerConnectionInOwnerThread(long sessionId, ChannelHandlerContext ctx);

    /** 在 owner 线程内向会话投递消息。 */
    boolean submitMessageInOwnerThread(long sessionId, int messageId, byte[] messageBytes);

    /** 在 owner 线程内停止全部会话。 */
    void stopAllSessionsInOwnerThread();

    /** 在 owner 线程内停止全部会话并清空状态。 */
    void shutdownInOwnerThread();

    /** 在 owner 线程内读取活跃会话数。 */
    int activeSessionCountInOwnerThread();

    /** 在 owner 线程内读取活跃连接数。 */
    int activeConnectionCountInOwnerThread();

    /** 在 owner 线程内判断会话是否活跃。 */
    boolean isSessionActiveInOwnerThread(long sessionId);

    /** 在 owner 线程内按会话 ID 读取连接上下文。 */
    ChannelHandlerContext connectionInOwnerThread(long sessionId);

    /** 在 owner 线程内读取活跃连接表的不可变快照。 */
    Map<Long, ChannelHandlerContext> connectionSnapshotInOwnerThread();
}
