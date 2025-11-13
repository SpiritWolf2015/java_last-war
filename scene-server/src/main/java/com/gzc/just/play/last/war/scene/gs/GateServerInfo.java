package com.gzc.just.play.last.war.scene.gs;

import io.netty.channel.Channel;
import java.net.InetSocketAddress;

/**
 * GateServer信息
 */
public class GateServerInfo {
    private int serverId;  // GateServer ID
    private Channel channel; // Netty连接通道
    private String password; // 认证密码
    private long lastPingTime; // 最后心跳时间
    private boolean isAuthenticated = false; // 是否已认证
    
    // Getter and Setter methods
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
    
    public String getPassword() {
        return password;
    }
    
    public void setPassword(String password) {
        this.password = password;
    }
    
    public long getLastPingTime() {
        return lastPingTime;
    }
    
    public void setLastPingTime(long lastPingTime) {
        this.lastPingTime = lastPingTime;
    }
    
    public boolean isAuthenticated() {
        return isAuthenticated;
    }
    
    public void setAuthenticated(boolean authenticated) {
        isAuthenticated = authenticated;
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
     * 检查是否超时
     * @param timeoutMillis 超时时间(毫秒)
     */
    public boolean isTimeout(long timeoutMillis) {
        return System.currentTimeMillis() - lastPingTime > timeoutMillis;
    }
}