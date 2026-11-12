package com.gzc.just.play.last.war.robotclient;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;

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
    private final AtomicBoolean connected = new AtomicBoolean(false);

    private final AtomicLong lastHeartbeatTime = new AtomicLong(0);

    private final AtomicLong loginTime = new AtomicLong(0);

    // 统计信息
    private final AtomicLong messageCount = new AtomicLong(0);

    private final AtomicLong sendCount = new AtomicLong(0);

    private final AtomicLong recvCount = new AtomicLong(0);

    private final MessageHandlerScanner messageHandlerScanner;

    private final MessageDeserializerScanner messageDeserializerScanner;

    public RobotClient(long robotId, String username, String password, String nickname,
        MessageHandlerScanner messageHandlerScanner,
        MessageDeserializerScanner messageDeserializerScanner) {
        this.robotId = robotId;
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.messageHandlerScanner = messageHandlerScanner;
        this.messageDeserializerScanner = messageDeserializerScanner;

        LOGGER.info("Robot client created: id={}, username={}", robotId, username);
    }

    /**
     * 连接到服务器
     */
    public boolean connect(RobotClientConfig config) {
        try {
            if (config == null) {
                throw new IllegalArgumentException("RobotClientConfig must not be null");
            }
            RobotClientConfig runtimeConfig = config.copy();
            LOGGER.info("Robot {} connecting to {}:{}", robotId, runtimeConfig.getLoginServerHost(),
                runtimeConfig.getLoginServerPort());

            nettyClient = new NettyRobotClient(runtimeConfig, messageHandlerScanner, messageDeserializerScanner);

            boolean success = nettyClient.connectToLoginServer(
                runtimeConfig.getLoginServerHost(),
                runtimeConfig.getLoginServerPort()).get();

            if (success) {
                connected.set(true);
                loginTime.set(System.currentTimeMillis());
                lastHeartbeatTime.set(System.currentTimeMillis());

                LOGGER.info("Robot {} connected successfully", robotId);
                return true;
            } else {
                connected.set(false);
                LOGGER.error("Robot {} failed to connect", robotId);
                return false;
            }
        } catch (Exception e) {
            connected.set(false);
            LOGGER.error("Robot {} failed to connect: {}", robotId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * 断开连接
     */
    public void disconnect() {
        try {
            LOGGER.info("Robot {} disconnecting", robotId);

            connected.set(false);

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
        return connected.get();
    }

    public long getLastHeartbeatTime() {
        // 如果有Netty客户端，优先使用Netty客户端的心跳时间
        if (nettyClient != null) {
            return nettyClient.getLastHeartbeatTime();
        }
        return lastHeartbeatTime.get();
    }

    public long getLoginTime() {
        return loginTime.get();
    }

    public long getMessageCount() {
        // 如果有Netty客户端，优先使用Netty客户端的消息计数
        if (nettyClient != null) {
            return nettyClient.getMessageCount();
        }
        return messageCount.get();
    }

    public long getSendCount() {
        // 如果有Netty客户端，优先使用Netty客户端的发送计数
        if (nettyClient != null) {
            return nettyClient.getSendCount();
        }
        return sendCount.get();
    }

    public long getRecvCount() {
        // 如果有Netty客户端，优先使用Netty客户端的接收计数
        if (nettyClient != null) {
            return nettyClient.getRecvCount();
        }
        return recvCount.get();
    }
}
