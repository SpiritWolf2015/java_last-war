package com.gzc.just.play.last.war.robotclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.robotclient.global.RobotCommandSink;

/**
 * 机器人客户端
 * 基于C++ Robot类实现
 * 使用NettyRobotClient进行实际的网络通信
 */
public class RobotClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(RobotClient.class);

    // 基本属性
    private final long robotId;

    private final String username;

    private final String password;

    private final String nickname;

    // 网络客户端
    private NettyRobotClient nettyClient;

    // 状态
    /** 连接状态：只由全局 actor 线程独占读写。 */
    private boolean connected = false;

    /** lastHeartbeatTime：只由全局 actor 线程独占读写。 */
    private long lastHeartbeatTime = 0L;

    /** loginTime：只由全局 actor 线程独占读写。 */
    private long loginTime = 0L;

    // 统计信息
    /** messageCount：只由全局 actor 线程独占读写。 */
    private long messageCount = 0L;

    /** sendCount：只由全局 actor 线程独占读写。 */
    private long sendCount = 0L;

    /** recvCount：只由全局 actor 线程独占读写。 */
    private long recvCount = 0L;

    private final MessageHandlerScanner messageHandlerScanner;

    private final MessageDeserializerScanner messageDeserializerScanner;

    /** 状态唯一 owner 命令通道，由管理器显式注入。 */
    private final ProcessStateChannel stateChannel;

    /** tick 驱动注册通道，由管理器显式注入。 */
    private final RobotCommandSink tickSink;

    public RobotClient(long robotId, String username, String password, String nickname,
        MessageHandlerScanner messageHandlerScanner,
        MessageDeserializerScanner messageDeserializerScanner,
        ProcessStateChannel stateChannel, RobotCommandSink tickSink) {
        this.robotId = robotId;
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.messageHandlerScanner = messageHandlerScanner;
        this.messageDeserializerScanner = messageDeserializerScanner;
        this.stateChannel = stateChannel;
        this.tickSink = tickSink;

        LOGGER.info("Robot client created: id={}, username={}", robotId, username);
    }

    /**
     * 连接到服务器
     */
    public void connect(RobotClientConfig config, java.util.function.Consumer<Boolean> observer) {
        try {
            if (config == null) {
                throw new IllegalArgumentException("RobotClientConfig must not be null");
            }
            RobotClientConfig runtimeConfig = config.copy();
            LOGGER.info("Robot {} connecting to {}:{}", robotId, runtimeConfig.getLoginServerHost(),
                runtimeConfig.getLoginServerPort());

            nettyClient = new NettyRobotClient(runtimeConfig, messageHandlerScanner, messageDeserializerScanner);
            nettyClient.configureStateChannel(stateChannel, tickSink);

            nettyClient.connectToLoginServer(
                runtimeConfig.getLoginServerHost(),
                runtimeConfig.getLoginServerPort()).whenComplete(new RobotConnectResultCallback(this, observer));
        } catch (Exception e) {
            connected = false;
            LOGGER.error("Robot {} failed to connect: {}", robotId, e.getMessage(), e);
            observer.accept(false);
        }
    }

    /** 连接结果回投入口：由连接命令完成 Future 后在 robot 全局 actor 内执行。 */
    public void onConnectResult(boolean success, java.util.function.Consumer<Boolean> observer) {
        if (success) {
            connected = true;
            loginTime = System.currentTimeMillis();
            lastHeartbeatTime = System.currentTimeMillis();
            LOGGER.info("Robot {} connected successfully", robotId);
        } else {
            connected = false;
            LOGGER.error("Robot {} failed to connect", robotId);
        }
        observer.accept(success);
    }

    /**
     * 断开连接
     */
    public void disconnect() {
        try {
            LOGGER.info("Robot {} disconnecting", robotId);

            connected = false;

            if (nettyClient != null) {
                // shutdown 会连带关闭该机器人的命名 executor 与 workerGroup（重连时 connect 会重建）
                nettyClient.shutdown();
                nettyClient = null;
            }

            LOGGER.info("Robot {} disconnected successfully", robotId);
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to disconnect: {}", robotId, e.getMessage(), e);
        }
    }

    // Getter 方法
    public long getRobotId() {
        return robotId;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getNickname() {
        return nickname;
    }

    public boolean isConnected() {
        return connected;
    }

    public long getLastHeartbeatTime() {
        // 如果有Netty客户端，优先使用Netty客户端的心跳时间
        if (nettyClient != null) {
            return nettyClient.getLastHeartbeatTime();
        }
        return lastHeartbeatTime;
    }

    public long getLoginTime() {
        return loginTime;
    }

    public long getMessageCount() {
        // 如果有Netty客户端，优先使用Netty客户端的消息计数
        if (nettyClient != null) {
            return nettyClient.getMessageCount();
        }
        return messageCount;
    }

    public long getSendCount() {
        // 如果有Netty客户端，优先使用Netty客户端的发送计数
        if (nettyClient != null) {
            return nettyClient.getSendCount();
        }
        return sendCount;
    }

    public long getRecvCount() {
        // 如果有Netty客户端，优先使用Netty客户端的接收计数
        if (nettyClient != null) {
            return nettyClient.getRecvCount();
        }
        return recvCount;
    }
}
