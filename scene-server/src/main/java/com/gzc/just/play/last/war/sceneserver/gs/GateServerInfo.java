package com.gzc.just.play.last.war.sceneserver.gs;

import io.netty.channel.Channel;

import java.net.InetSocketAddress;

public class GateServerInfo {
    private int serverId;
    private Channel channel;
    private String password;
    private long lastPingTime;
    private boolean authenticated = false;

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
        return authenticated;
    }

    public void setAuthenticated(boolean authenticated) {
        this.authenticated = authenticated;
    }

    public InetSocketAddress getRemoteAddress() {
        if (channel != null && channel.remoteAddress() instanceof InetSocketAddress) {
            return (InetSocketAddress) channel.remoteAddress();
        }
        return null;
    }

    public void updatePingTime() {
        this.lastPingTime = System.currentTimeMillis();
    }

    public boolean isTimeout(long timeoutMillis) {
        return System.currentTimeMillis() - lastPingTime > timeoutMillis;
    }

    public String getChannelId() {
        return channel != null ? channel.id().asLongText() : null;
    }
}
