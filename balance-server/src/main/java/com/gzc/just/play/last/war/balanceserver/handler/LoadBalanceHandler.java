package com.gzc.just.play.last.war.balanceserver.handler;

import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**

 * 负载均衡处理器

 * 处理负载均衡相关的消息，如获取最少负载的服务器

 */
public class LoadBalanceHandler implements SimpleMessageHandler, LoadBalanceOwnerSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoadBalanceHandler.class);

    private final ServerManager serverManager;

    /** 进程全局 actor 命令投递窄接口。 */
    private final GlobalActorCommandSink commandSink;

    /**
     * 构造负载均衡处理器。
     *
     * @param serverManager 平衡服服务器视图管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     */
    public LoadBalanceHandler(ServerManager serverManager, GlobalActorCommandSink commandSink) {
        this.serverManager = serverManager;
        this.commandSink = commandSink;
    }

    private static final int LOAD_BALANCE = 2002;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：负载均衡入站连接虚拟线程 → 进程全局 actor
        commandSink.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new LoadBalanceCommand(this, message, ctx));
    }

    /** 在进程全局 actor 线程内承接原动作链。 */
    @Override
    public void handleLoadBalanceInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception {

        // 从消息中解析服务器类型（可选）

        String serverType = extractServerType(message);

        // 获取最少负载的服务器

        Map<String, Object> serverInfo;

        if (serverType != null && !serverType.trim().isEmpty()) {

            // 获取指定类型的最少负载服务器

            serverInfo = serverManager.getLeastLoadedServerByType(serverType);

            LOGGER.info("Client requested least loaded server of type: {}", serverType);

        } else {

            // 获取任意类型的最少负载服务器

            serverInfo = serverManager.getLeastLoadedServer();

            LOGGER.info("Client requested least loaded server of any type");

        }

        // 发送负载均衡响应

        if (serverInfo != null) {

            sendLoadBalanceResponse(ctx, serverInfo, true, "Server selected successfully");

            LOGGER.info("Selected server: {} ({})",

                serverInfo.get("serverId"), serverInfo.get("serverName"));

        } else {

            sendLoadBalanceResponse(ctx, null, false, "No suitable server available");

            LOGGER.warn("No suitable server available for request");

        }

    }

    private String extractServerType(Object message) {

        // 实际实现中应该从消息对象中解析服务器类型

        // 这里返回示例值

        return "scene"; // 示例，默认返回场景服务器类型

    }

    private void sendLoadBalanceResponse(ChannelHandlerContext ctx, Map<String, Object> serverInfo,

        boolean success, String message) {

        // 实际实现中应该构造并发送负载均衡响应消息

        LOGGER.info("Sending load balance response: success={}, message={}", success, message);

        // 示例：打印服务器信息内容（实际实现中应该将信息序列化为响应消息）

        if (success && serverInfo != null) {

            LOGGER.debug("Selected server info:");

            LOGGER.debug("Server ID: {}", serverInfo.get("serverId"));

            LOGGER.debug("Server Name: {}", serverInfo.get("serverName"));

            LOGGER.debug("Server Type: {}", serverInfo.get("serverType"));

            LOGGER.debug("Server Host: {}", serverInfo.get("host"));

            LOGGER.debug("Server Port: {}", serverInfo.get("port"));

            LOGGER.debug("Current Load: {}", serverInfo.get("load"));

            LOGGER.debug("Max Load: {}", serverInfo.get("maxLoad"));

        }

    }

    @Override

    public int getMessageId() {

        return LOAD_BALANCE;

    }

    @Override

    public String getName() {

        return "LoadBalanceHandler";

    }

    @Override

    public Logger getLogger() {

        return LOGGER;

    }

}
