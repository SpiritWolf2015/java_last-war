package com.gzc.just.play.last.war.robotclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 机器人客户端
 * 基于C++ Robot类实现
 */
public class RobotClient {
    private static final Logger logger = LoggerFactory.getLogger(RobotClient.class);
    
    // 基本属性
    private final long robotId;
    private final String username;
    private final String password;
    private final String nickname;
    
    // 状态
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicLong lastHeartbeatTime = new AtomicLong(0);
    private final AtomicLong loginTime = new AtomicLong(0);
    
    // 统计信息
    private final AtomicLong messageCount = new AtomicLong(0);
    private final AtomicLong sendCount = new AtomicLong(0);
    private final AtomicLong recvCount = new AtomicLong(0);
    
    public RobotClient(long robotId, String username, String password, String nickname) {
        this.robotId = robotId;
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        
        logger.info("Robot client created: id={}, username={}", robotId, username);
    }
    
    /**
     * 连接到服务器
     */
    public boolean connect(String host, int port) {
        try {
            logger.info("Robot {} connecting to {}:{}", robotId, host, port);
            
            // 模拟连接过程
            Thread.sleep(100);
            
            connected.set(true);
            loginTime.set(System.currentTimeMillis());
            lastHeartbeatTime.set(System.currentTimeMillis());
            
            logger.info("Robot {} connected successfully", robotId);
            return true;
        } catch (Exception e) {
            logger.error("Robot {} failed to connect: {}", robotId, e.getMessage(), e);
            return false;
        }
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        try {
            logger.info("Robot {} disconnecting", robotId);
            
            connected.set(false);
            
            logger.info("Robot {} disconnected successfully", robotId);
        } catch (Exception e) {
            logger.error("Robot {} failed to disconnect: {}", robotId, e.getMessage(), e);
        }
    }
    
    /**
     * 发送消息
     */
    public boolean sendMessage(byte[] message) {
        if (!connected.get()) {
            logger.warn("Robot {} not connected, cannot send message", robotId);
            return false;
        }
        
        try {
            // 模拟发送过程
            Thread.sleep(10);
            sendCount.incrementAndGet();
            
            logger.debug("Robot {} sent message: {} bytes", robotId, message.length);
            return true;
        } catch (Exception e) {
            logger.error("Robot {} failed to send message: {}", robotId, e.getMessage(), e);
            return false;
        }
    }
    
    /**
     * 发送心跳
     */
    public boolean sendHeartbeat() {
        if (!connected.get()) {
            return false;
        }
        
        try {
            // 模拟心跳发送
            Thread.sleep(5);
            lastHeartbeatTime.set(System.currentTimeMillis());
            
            logger.debug("Robot {} sent heartbeat", robotId);
            return true;
        } catch (Exception e) {
            logger.error("Robot {} failed to send heartbeat: {}", robotId, e.getMessage(), e);
            return false;
        }
    }
    
    /**
     * 处理接收到的消息
     */
    public void onMessageReceived(byte[] message) {
        try {
            recvCount.incrementAndGet();
            lastHeartbeatTime.set(System.currentTimeMillis());
            
            logger.debug("Robot {} received message: {} bytes", robotId, message.length);
            
            // 简单的消息处理逻辑
            if (message.length < 4) {
                logger.warn("Robot {} received invalid message, too short", robotId);
                return;
            }
            
            int messageId = ((message[0] & 0xFF) << 24) |
                           ((message[1] & 0xFF) << 16) |
                           ((message[2] & 0xFF) << 8) |
                           (message[3] & 0xFF);
            
            switch (messageId) {
                case 1: // 登录响应
                    logger.info("Robot {} received login response", robotId);
                    break;
                case 2: // 心跳响应
                    logger.debug("Robot {} received heartbeat response", robotId);
                    break;
                default:
                    logger.debug("Robot {} received unknown message: {}", robotId, messageId);
                    break;
            }
        } catch (Exception e) {
            logger.error("Robot {} failed to process message: {}", robotId, e.getMessage(), e);
        }
    }
    
    // Getters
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
        return lastHeartbeatTime.get();
    }
    
    public long getLoginTime() {
        return loginTime.get();
    }
    
    public long getMessageCount() {
        return messageCount.get();
    }
    
    public long getSendCount() {
        return sendCount.get();
    }
    
    public long getRecvCount() {
        return recvCount.get();
    }
}