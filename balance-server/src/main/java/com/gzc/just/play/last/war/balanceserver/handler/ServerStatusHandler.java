package com.gzc.just.play.last.war.balanceserver.handler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**

 * 服务器状态处理器

 * 处理获取服务器状态的消息

 */
public class ServerStatusHandler implements SimpleMessageHandler, ServerStatusOwnerSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(ServerStatusHandler.class);

    private final ServerManager serverManager;

    /** 进程全局 actor 命令投递窄接口。 */
    private final GlobalActorCommandSink commandSink;

    /**
     * 构造服务器状态处理器。
     *
     * @param serverManager 平衡服服务器视图管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     */
    public ServerStatusHandler(ServerManager serverManager, GlobalActorCommandSink commandSink) {
        this.serverManager = serverManager;
        this.commandSink = commandSink;
    }

    private static final int SERVER_STATUS = 2001;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：服务器状态入站连接虚拟线程 → 进程全局 actor
        commandSink.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new ServerStatusCommand(this, message, ctx));
    }

    /** 在进程全局 actor 线程内承接原动作链。 */
    @Override
    public void handleServerStatusInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception {

        // 从消息中解析服务器ID（如果有）

        Long serverId = extractServerId(message);

        // 获取服务器状态

        Map<String, Object> serverStatus;

        if (serverId != null) {

            // 获取特定服务器的状态

            serverStatus = serverManager.getServerStatus(serverId);

        } else {

            // 获取所有服务器的状态

            List<Map<String, Object>> allServerStatus = serverManager.getAllServerStatus();

            // 发送服务器状态响应

            sendServerStatusResponse(ctx, allServerStatus, true, "Server status retrieved successfully");

            LOGGER.info("Client requested all server status, returning {} servers", allServerStatus.size());

            return;

        }

        // 发送服务器状态响应

        if (serverStatus != null) {

            List<Map<String, Object>> statusList = new ArrayList<>();

            statusList.add(serverStatus);

            sendServerStatusResponse(ctx, statusList, true, "Server status retrieved successfully");

            LOGGER.info("Client requested status for server: {}", serverId);

        } else {

            sendServerStatusResponse(ctx, new ArrayList<>(), false, "Server not found: " + serverId);

            LOGGER.warn("Client requested status for non-existent server: {}", serverId);

        }

    }

    private Long extractServerId(Object message) {

        // 实际实现中应该从消息对象中解析服务器ID

        // 这里返回null表示获取所有服务器的状态

        return null;

    }

    private void sendServerStatusResponse(ChannelHandlerContext ctx, List<Map<String, Object>> serverStatusList,

        boolean success, String message) {

        // 实际实现中应该构造并发送服务器状态响应消息

        LOGGER.info("Sending server status response: success={}, message={}, serverCount={}",

            success, message, serverStatusList.size());

        // 示例：打印服务器状态内容（实际实现中应该将状态序列化为响应消息）

        if (success && !serverStatusList.isEmpty()) {

            LOGGER.debug("Server status content:");

            for (Map<String, Object> serverStatus : serverStatusList) {

                LOGGER.debug("Server ID: {}, Name: {}, Type: {}, Status: {}, Load: {}",

                    serverStatus.get("serverId"),

                    serverStatus.get("serverName"),

                    serverStatus.get("serverType"),

                    serverStatus.get("status"),

                    serverStatus.get("load"));

            }

        }

    }

    @Override

    public int getMessageId() {

        return SERVER_STATUS;

    }

    @Override

    public String getName() {

        return "ServerStatusHandler";

    }

    @Override

    public Logger getLogger() {

        return LOGGER;

    }

}
