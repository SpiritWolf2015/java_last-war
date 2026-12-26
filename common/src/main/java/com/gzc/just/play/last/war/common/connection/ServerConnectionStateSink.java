package com.gzc.just.play.last.war.common.connection;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;

/** 连接管理器状态在单 owner 线程内的窄接口：命令只依赖本接口，SHALL NOT 持有管理器根对象。 */
public interface ServerConnectionStateSink {

    /** 在 owner 线程内注册服务器连接配置。 */
    void registerConfigInOwnerThread(ConnectionServerType serverType, ServerConfig config,
        Consumer<Channel> onConnected);

    /** 在 owner 线程内尝试发送消息。 */
    boolean trySendMsgInOwnerThread(ConnectionServerType serverType, int msgId, Object msg);

    /** 在 owner 线程内承接连接结果回调。 */
    void handleConnectResultInOwnerThread(ChannelFuture connectFuture, ConnectionServerType serverType,
        ServerConfig config, CompletableFuture<Channel> future);

    /** 在 owner 线程内承接连接成功回调。 */
    void onConnectSuccessInOwnerThread(ConnectionServerType serverType, ConnectionFsm fsm, Channel channel);

    /** 在 owner 线程内承接连接失败回调。 */
    void onConnectFailureInOwnerThread(ConnectionServerType serverType, ConnectionFsm fsm, ServerConfig config);

    /** 在 owner 线程内驱动状态机。 */
    void driveStateInOwnerThread(ConnectionServerType serverType, ConnectionFsm fsm);

    /** 在 owner 线程内执行一次心跳巡检。 */
    void heartbeatTickInOwnerThread();

    /** 在 owner 线程内启动心跳调度。 */
    void startHeartbeatInOwnerThread();

    /** 在 owner 线程内停止心跳调度。 */
    void stopHeartbeatInOwnerThread();

    /** 在 owner 线程内处理断连。 */
    void handleDisconnectionInOwnerThread(ConnectionServerType serverType, Channel channel);

    /** 在 owner 线程内处理入站服务器间消息。 */
    void handleServerMessageInOwnerThread(ChannelHandlerContext ctx, ConnectionServerType serverType,
        ServerMessage serverMessage);

    /** 在 owner 线程内关闭连接与调度器。 */
    void shutdownInOwnerThread();

    /** 在 owner 线程内读取指定类型的连接。 */
    Channel connectionInOwnerThread(ConnectionServerType serverType);

    /** 在 owner 线程内读取指定类型的全部连接。 */
    List<Channel> channelsInOwnerThread(ConnectionServerType serverType);

    /** 在 owner 线程内读取连接状态快照。 */
    Map<ConnectionServerType, Boolean> statusSnapshotInOwnerThread();

    /** 在 owner 线程内按查询类别读取布尔状态。 */
    boolean booleanStateInOwnerThread(ConnectionServerType serverType, int kind);
}
