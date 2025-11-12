package com.gzc.just.play.last.war.gate.ss;

import io.netty.channel.Channel;
import lombok.Data;

import java.net.InetSocketAddress;

/**
 * SceneServer连接信息
 */
@Data
public class SceneServerInfo {
    private int serverId;  // SceneServer ID
    private String host;    // SceneServer地址
    private int port;      // SceneServer端口
    private Channel channel; // Netty连接通道
    private long lastPingTime; // 最后一次心跳时间
    private boolean isConnected = false; // 是否已连接
    
    // 显式添加getter和setter方法，确保编译器能够识别
    public String getHost() {
        return host;
    }
    
    public void setHost(String host) {
        this.host = host;
    }
    
    public int getPort() {
        return port;
    }
    
    public void setPort(int port) {
        this.port = port;
    }
    
    public int getServerId() {
        return serverId;
    }
    
    public void setServerId(int serverId) {
        this.serverId = serverId;
    }
    
    public Channel getChannel() {
        return channel;
    }
    
    public void setChannel(Channel channel) {
        this.channel = channel;
    }
    
    public boolean isConnected() {
        return isConnected;
    }
    
    public void setConnected(boolean connected) {
        isConnected = connected;
    }
    
    public long getLastPingTime() {
        return lastPingTime;
    }
    
    public void setLastPingTime(long lastPingTime) {
        this.lastPingTime = lastPingTime;
    }
    
    /**
     * 获取远程地址
     */
    public InetSocketAddress getRemoteAddress() {
        if (channel != null && channel.remoteAddress() instanceof InetSocketAddress) {
            return (InetSocketAddress) channel.remoteAddress();
        }
        return null;
    }
    
    /**
     * 更新心跳时间
     */
    public void updatePingTime() {
        this.lastPingTime = System.currentTimeMillis();
    }
    
    /**
     * 检查连接是否超时
     * @param timeoutMillis 超时时间(毫秒)
     */
    public boolean isTimeout(long timeoutMillis) {
        return System.currentTimeMillis() - lastPingTime > timeoutMillis;
    }
}