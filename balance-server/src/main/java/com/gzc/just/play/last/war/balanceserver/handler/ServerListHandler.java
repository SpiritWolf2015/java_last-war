package com.gzc.just.play.last.war.balanceserver.handler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.balanceserver.manager.ServerInfo;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**

 * 服务器列表处理器

 * 处理获取服务器列表的消息

 */
public class ServerListHandler implements SimpleMessageHandler, ServerListOwnerSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(ServerListHandler.class);

    private final ServerManager serverManager;

    /** 进程全局 actor 命令投递窄接口。 */
    private final GlobalActorCommandSink commandSink;

    /**
     * 构造服务器列表处理器。
     *
     * @param serverManager 平衡服服务器视图管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     */
    public ServerListHandler(ServerManager serverManager, GlobalActorCommandSink commandSink) {
        this.serverManager = serverManager;
        this.commandSink = commandSink;
    }

    private static final int SERVER_LIST = 2003;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：服务器列表入站连接虚拟线程 → 进程全局 actor
        commandSink.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new ServerListCommand(this, message, ctx));
    }

    /** 在进程全局 actor 线程内承接原动作链。 */
    @Override
    public void handleServerListInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception {

        // 从消息中解析服务器类型（可选）

        String serverType = extractServerType(message);

        // 获取服务器列表

        List<Map<String, Object>> serverList;

        if (serverType != null && !serverType.trim().isEmpty()) {

            // 获取指定类型的服务器列表

            serverList = serverManager.getServersByType(serverType);

            LOGGER.info("Client requested server list of type: {}", serverType);

        } else {

            // 获取所有服务器的列表

            List<ServerInfo> serverInfoList = serverManager.getAllServers();

            // 转换为Map列表

            serverList = new ArrayList<>();

            for (ServerInfo serverInfo : serverInfoList) {

                Map<String, Object> serverMap = new HashMap<>();

                serverMap.put("serverId", serverInfo.getServerId());

                serverMap.put("serverName", serverInfo.getServerName());

                serverMap.put("serverType", serverInfo.getServerType());

                serverMap.put("host", serverInfo.getHost());

                serverMap.put("port", serverInfo.getPort());

                serverMap.put("load", serverInfo.getCurrentLoad());

                serverMap.put("maxLoad", serverInfo.getMaxLoad());

                serverMap.put("status", serverInfo.getStatus());

                serverMap.put("registerTime", serverInfo.getRegisterTime());

                serverMap.put("lastHeartbeatTime", serverInfo.getLastHeartbeatTime());

                serverMap.put("loadPercentage", serverInfo.getLoadPercentage());

                serverList.add(serverMap);

            }

            LOGGER.info("Client requested all server list");

        }

        // 发送服务器列表响应

        sendServerListResponse(ctx, serverList, true, "Server list retrieved successfully");

        LOGGER.info("Returning {} servers in the list", serverList.size());

    }

    private String extractServerType(Object message) {

        // 实际实现中应该从消息对象中解析服务器类型

        // 这里返回null表示获取所有服务器

        return null;

    }

    private void sendServerListResponse(ChannelHandlerContext ctx, List<Map<String, Object>> serverList,

        boolean success, String message) {

        // 实际实现中应该构造并发送服务器列表响应消息

        LOGGER.info("Sending server list response: success={}, message={}, serverCount={}",

            success, message, serverList.size());

        // 示例：打印服务器列表内容（实际实现中应该将列表序列化为响应消息）

        if (success && !serverList.isEmpty()) {

            LOGGER.debug("Server list content:");

            for (Map<String, Object> server : serverList) {

                LOGGER.debug("Server ID: {}, Name: {}, Type: {}, Status: {}, Load: {}/{}",

                    server.get("serverId"),

                    server.get("serverName"),

                    server.get("serverType"),

                    server.get("status"),

                    server.get("load"),

                    server.get("maxLoad"));

            }

        }

    }

    @Override

    public int getMessageId() {

        return SERVER_LIST;

    }

    @Override

    public String getName() {

        return "ServerListHandler";

    }

    @Override

    public Logger getLogger() {

        return LOGGER;

    }

}
