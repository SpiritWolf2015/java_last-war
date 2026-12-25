package com.gzc.just.play.last.war.balanceserver.manager;

/** 服务器信息：balance handler 查询用的一份服务器视图。 */
public class ServerInfo {
    private final long serverId;

    private final String serverName;

    private final String serverType;

    private final String host;

    private final int port;

    /** 当前负载：批 H 命令化后仅由 balance 全局 actor 线程读写。 */
    private int currentLoad;

    private final int maxLoad;

    /** 服务状态：仅由 balance 全局 actor 线程读写。 */
    private String status;

    private final long registerTime;

    /** 最近心跳时间：仅由 balance 全局 actor 线程读写。 */
    private long lastHeartbeatTime;

    public ServerInfo(long serverId, String serverName, String serverType, String host, int port,
        int currentLoad, int maxLoad, String status, long registerTime) {
        this.serverId = serverId;
        this.serverName = serverName;
        this.serverType = serverType;
        this.host = host;
        this.port = port;
        this.currentLoad = currentLoad;
        this.maxLoad = maxLoad;
        this.status = status;
        this.registerTime = registerTime;
        this.lastHeartbeatTime = registerTime;
    }

    public long getServerId() {
        return serverId;
    }

    public String getServerName() {
        return serverName;
    }

    public String getServerType() {
        return serverType;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public int getCurrentLoad() {
        return currentLoad;
    }

    public int getMaxLoad() {
        return maxLoad;
    }

    public String getStatus() {
        return status;
    }

    public long getRegisterTime() {
        return registerTime;
    }

    public long getLastHeartbeatTime() {
        return lastHeartbeatTime;
    }

    public void setCurrentLoad(int currentLoad) {
        this.currentLoad = currentLoad;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void setLastHeartbeatTime(long lastHeartbeatTime) {
        this.lastHeartbeatTime = lastHeartbeatTime;
    }

    public double getLoadPercentage() {
        return maxLoad > 0 ? (double) currentLoad / maxLoad * 100 : 0;
    }
}
