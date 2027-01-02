package com.gzc.just.play.last.war.sceneserver.gs;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.inject.Singleton;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.sceneserver.process.GlobalActorCommandSink;

@Singleton
public class GateServerManager implements ProcessService, GateRegistryOwnerSink, GateServerLookup {

    /** 由图构造的默认实例。 */
    @Inject
    public GateServerManager() {
    }
    private static final Logger LOGGER = LoggerFactory.getLogger(GateServerManager.class);

    /** 进程全局 actor 的命令投递窄接口（由图入口显式接线）。 */
    private GlobalActorCommandSink globalActor;

    private int sceneServerPort;

    private String sceneServerPassword;

    private final Map<Integer, GateServerInfo> gateServers = new HashMap<>();

    private final Map<String, GateServerInfo> channelIdToServerMap = new HashMap<>();

    private final Map<Channel, GateServerInfo> channelToServerMap = new HashMap<>();

    private final ScheduledExecutorService scheduler =
        VirtualExecutors.newVirtualScheduledExecutor("scene-gate-server-manager");

    protected ScheduledExecutorService createScheduler() {
        return scheduler;
    }

    /** 显式注入监听端口与注册密码，由装配入口调用。 */
    public void configure(int sceneServerPort, String sceneServerPassword) {
        this.sceneServerPort = sceneServerPort;
        this.sceneServerPassword = sceneServerPassword;
    }

    /** 启动连接巡检，由装配入口显式调用。 */
    public void init() {
        LOGGER.info("Initializing GateServer manager, listenPort={}, password=***", sceneServerPort);
        scheduler.scheduleAtFixedRate(new ConnectionCheckTask(this), 30, 30, TimeUnit.SECONDS);
    }

    public void destroy() {
        LOGGER.info("Shutting down GateServer manager");
        scheduler.shutdownNow();
    }

    /** 由图入口显式接线进程全局 actor。 */
    public void setGlobalActor(GlobalActorCommandSink globalActor) {
        this.globalActor = globalActor;
    }

    /** 投递全局命令：进程级状态唯一的跨线程写入口，SHALL NOT 提供内联执行分支。 */
    public boolean submitGateCommand(ProcessGlobalCommand command) {
        if (globalActor == null) {
            LOGGER.warn("Global actor not wired, gate command rejected: command={}",
                command.getClass().getSimpleName());
            return false;
        }
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：GS 入站连接虚拟线程 → 进程全局 actor
        boolean accepted = globalActor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, command);
        if (!accepted) {
            LOGGER.error("Global actor rejected command: command={}", command.getClass().getSimpleName());
        }
        return accepted;
    }

    /** 在 owner 线程内完成 Gate 注册，返回是否成功。 */
    @Override
    public boolean registerGateServerInOwnerThread(Channel channel, int gsid, String pwd) {
        return registerGateServer(channel, gsid, pwd);
    }

    /** 在 owner 线程内按 channel 清理 Gate 路由。 */
    @Override
    public void removeGateServerInOwnerThread(Channel channel) {
        removeGateServer(channel);
    }

    /** 在 owner 线程内执行连接巡检。 */
    @Override
    public void checkConnectionsInOwnerThread() {
        checkConnections();
    }

    /** 在 owner 线程内按 channel 反查 Gate 连接信息。 */
    @Override
    public GateServerInfo getGateServerByChannelInOwnerThread(Channel channel) {
        return getGateServerByChannel(channel);
    }

    public void addGateServer(Channel channel, GateServerInfo serverInfo) {
        if (channel == null || serverInfo == null) {
            LOGGER.warn("Cannot add GateServer, channel or info is null");
            return;
        }

        serverInfo.setChannel(channel);
        serverInfo.updatePingTime();
        gateServers.put(serverInfo.getServerId(), serverInfo);

        String channelId = null;
        try {
            if (channel.id() != null) {
                channelId = channel.id().asLongText();
            }
        } catch (Exception ignored) {
            // ignore
        }
        if (channelId != null) {
            channelIdToServerMap.put(channelId, serverInfo);
        }

        channelToServerMap.put(channel, serverInfo);

        LOGGER.info("Added GateServer: id={}, remote={} ", serverInfo.getServerId(), serverInfo.getRemoteAddress());
    }

    public void onGateServerDisconnected(GateServerInfo serverInfo) {
        if (serverInfo == null) {
            return;
        }

        LOGGER.warn("GateServer disconnected: id={}", serverInfo.getServerId());
        gateServers.remove(serverInfo.getServerId());
        if (serverInfo.getChannelId() != null) {
            channelIdToServerMap.remove(serverInfo.getChannelId());
        }
        if (serverInfo.getChannel() != null) {
            channelToServerMap.remove(serverInfo.getChannel());
        }
    }

    public void sendToGateServer(Channel channel, int messageId, byte[] payload) {
        if (channel == null || !channel.isActive()) {
            LOGGER.warn("GateServer channel not active, cannot send message: {}", messageId);
            return;
        }
        if (payload == null || payload.length == 0) {
            LOGGER.warn("Payload is empty for message: {}", messageId);
            return;
        }

        // 使用 NetUtils 发送带 MessageID 头的字节消息
        NetUtils.sendByteMsg(channel, messageId, payload);
    }

    public void broadcastToAllGS(byte[] payload, int messageId) {
        if (payload == null) {
            return;
        }
        for (GateServerInfo serverInfo : gateServers.values()) {
            sendToGateServer(serverInfo.getChannel(), messageId, payload);
        }
    }

    public GateServerInfo getGateServer(int serverId) {
        return gateServers.get(serverId);
    }

    public Map<Integer, GateServerInfo> getGateServersMap() {
        return new HashMap<>(gateServers);
    }

    public Map<Channel, GateServerInfo> getChannelToServerMap() {
        return new HashMap<>(channelToServerMap);
    }

    public Map<Integer, GateServerInfo> getActiveGateServers() {
        Map<Integer, GateServerInfo> activeServers = new HashMap<>();
        for (Map.Entry<Integer, GateServerInfo> entry : gateServers.entrySet()) {
            Channel channel = null;
            // 查找对应的通道
            for (Map.Entry<Channel, GateServerInfo> channelEntry : channelToServerMap.entrySet()) {
                if (channelEntry.getValue().equals(entry.getValue())) {
                    channel = channelEntry.getKey();
                    break;
                }
            }

            if (channel != null && channel.isActive()) {
                activeServers.put(entry.getKey(), entry.getValue());
            }
        }
        return activeServers;
    }

    public int getGateServerCount() {
        return gateServers.size();
    }

    public void removeGateServer(Channel channel) {
        GateServerInfo serverInfo = channelToServerMap.get(channel);
        if (serverInfo != null) {
            gateServers.remove(serverInfo.getServerId());
            channelToServerMap.remove(channel);
            if (serverInfo.getChannelId() != null) {
                channelIdToServerMap.remove(serverInfo.getChannelId());
            }
            LOGGER.info("Removed GateServer: id={}", serverInfo.getServerId());
        }
    }

    void checkConnections() {
        LOGGER.debug("Checking connections for {} GateServers", gateServers.size());
        long timeoutMillis = 60_000L;
        for (GateServerInfo serverInfo : gateServers.values()) {
            Channel channel = serverInfo.getChannel();
            if (channel == null || !channel.isActive()) {
                LOGGER.warn("GateServer {} connection lost", serverInfo.getServerId());
                removeGateServer(channel);
            } else if (serverInfo.isTimeout(timeoutMillis)) {
                LOGGER.warn("GateServer {} connection timeout, closing channel", serverInfo.getServerId());
                channel.close();
                onGateServerDisconnected(serverInfo);
            } else {
                serverInfo.updatePingTime();
            }
        }
    }

    public GateServerInfo getGateServerByChannel(Channel channel) {
        return channelToServerMap.get(channel);
    }

    /**
     * 处理 GateServer 注册：建立 gsid -> channel 的路由表。
     *
     * 注意：这里的 password 校验是“最低成本”防护；AllInOne/本地环境可使用默认值。
     */
    public boolean registerGateServer(Channel channel, int gsid, String pwd) {
        if (channel == null) {
            return false;
        }
        if (gsid <= 0) {
            LOGGER.warn("GateServer register rejected: invalid gsid={}, remote={}", gsid, channel.remoteAddress());
            return false;
        }

        String expected = sceneServerPassword != null ? sceneServerPassword : "";
        String actual = pwd != null ? pwd : "";
        if (!expected.equals(actual)) {
            LOGGER.warn("GateServer register rejected: bad password, gsid={}, remote={}", gsid,
                channel.remoteAddress());
            return false;
        }

        GateServerInfo existing = gateServers.get(gsid);
        if (existing != null && existing.getChannel() != null && existing.getChannel() != channel) {
            try {
                existing.getChannel().close();
            } catch (Exception ignore) {
                // ignore
            }
        }

        GateServerInfo info = new GateServerInfo();
        info.setServerId(gsid);
        info.setPassword(actual);
        info.setAuthenticated(true);

        addGateServer(channel, info);
        return true;
    }
}
