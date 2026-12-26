package com.gzc.just.play.last.war.balanceserver.handler;

import java.util.HashMap;
import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**

 * 健康检查处理器

 * 处理服务器健康检查相关的消息

 */
public class HealthCheckHandler implements SimpleMessageHandler, HealthCheckOwnerSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(HealthCheckHandler.class);

    private final ServerManager serverManager;

    /** 进程全局 actor 命令投递窄接口。 */
    private final GlobalActorCommandSink commandSink;

    /**
     * 构造健康检查处理器。
     *
     * @param serverManager 平衡服服务器视图管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     */
    public HealthCheckHandler(ServerManager serverManager, GlobalActorCommandSink commandSink) {
        this.serverManager = serverManager;
        this.commandSink = commandSink;
    }

    private static final int HEALTH_CHECK = 2004;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：健康检查入站连接虚拟线程 → 进程全局 actor
        commandSink.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new HealthCheckCommand(this, message, ctx));
    }

    /** 在进程全局 actor 线程内承接原动作链。 */
    @Override
    public void handleHealthCheckInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception {

        // 从上下文中获取服务器ID（如果是服务器自身发送的心跳）

        io.netty.util.AttributeKey<Long> serverIdKey = io.netty.util.AttributeKey.valueOf("serverId");

        Long serverId = ctx.channel().attr(serverIdKey).get();

        if (serverId != null) {

            // 处理服务器发送的心跳消息

            handleServerHeartbeat(serverId, message, ctx);

        } else {

            // 处理客户端请求的健康检查消息

            handleClientHealthCheck(message, ctx);

        }

    }

    /**

     * 处理服务器发送的心跳消息

     */
    private void handleServerHeartbeat(Long serverId, Object message, ChannelHandlerContext ctx) {

        // 从消息中解析服务器状态

        Map<String, Object> serverStatus = extractServerStatus(message);

        // 更新服务器状态

        if (serverManager.updateServerStatus(serverId, serverStatus)) {

            LOGGER.info("Received heartbeat from server: {}", serverId);

            // 发送心跳确认响应

            sendHeartbeatResponse(ctx, true, "Heartbeat received");

        } else {

            LOGGER.warn("Failed to update status for server: {}", serverId);

            // 发送心跳失败响应

            sendHeartbeatResponse(ctx, false, "Failed to update server status");

        }

    }

    /**

     * 处理客户端请求的健康检查消息

     */
    private void handleClientHealthCheck(Object message, ChannelHandlerContext ctx) {

        // 从消息中解析要检查的服务器ID（如果有）

        Long targetServerId = extractTargetServerId(message);

        Map<String, Object> healthStatus;

        if (targetServerId != null) {

            // 获取特定服务器的健康状态

            healthStatus = serverManager.getServerHealthStatus(targetServerId);

            // 发送健康检查响应

            if (healthStatus != null) {

                sendHealthCheckResponse(ctx, healthStatus, true, "Server health status retrieved");

                LOGGER.info("Client requested health check for server: {}", targetServerId);

            } else {

                sendHealthCheckResponse(ctx, null, false, "Server not found: " + targetServerId);

                LOGGER.warn("Client requested health check for non-existent server: {}", targetServerId);

            }

        } else {

            // 获取平衡服务器自身的健康状态

            healthStatus = new HashMap<>();

            healthStatus.put("serverId", 0); // 平衡服务器ID

            healthStatus.put("serverType", "balance");

            healthStatus.put("status", "healthy");

            healthStatus.put("uptime", System.currentTimeMillis() - serverManager.getStartTime());

            healthStatus.put("activeConnections", serverManager.getActiveConnectionCount());

            healthStatus.put("totalServers", serverManager.getTotalServerCount());

            sendHealthCheckResponse(ctx, healthStatus, true, "Balance server health status");

            LOGGER.info("Client requested balance server health check");

        }

    }

    private Map<String, Object> extractServerStatus(Object message) {

        // 实际实现中应该从消息对象中解析服务器状态

        // 这里返回示例值

        return Map.of(

            "load", 50, // 示例负载

            "status", "running", // 示例状态

            "memory", 1024, // 示例内存使用(MB)

            "cpu", 30 // 示例CPU使用率(%)

        );

    }

    private Long extractTargetServerId(Object message) {

        // 实际实现中应该从消息对象中解析目标服务器ID

        // 这里返回null表示检查平衡服务器自身

        return null;

    }

    private void sendHeartbeatResponse(ChannelHandlerContext ctx, boolean success, String message) {

        // 实际实现中应该构造并发送心跳响应消息

        LOGGER.info("Sending heartbeat response: success={}, message={}", success, message);

    }

    private void sendHealthCheckResponse(ChannelHandlerContext ctx, Map<String, Object> healthStatus,

        boolean success, String message) {

        // 实际实现中应该构造并发送健康检查响应消息

        LOGGER.info("Sending health check response: success={}, message={}", success, message);

        // 示例：打印健康状态内容（实际实现中应该将状态序列化为响应消息）

        if (success && healthStatus != null) {

            LOGGER.debug("Health status content:");

            for (Map.Entry<String, Object> entry : healthStatus.entrySet()) {

                LOGGER.debug("{}: {}", entry.getKey(), entry.getValue());

            }

        }

    }

    @Override

    public int getMessageId() {

        return HEALTH_CHECK;

    }

    @Override

    public String getName() {

        return "HealthCheckHandler";

    }

    @Override

    public Logger getLogger() {

        return LOGGER;

    }

}
