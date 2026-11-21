package com.gzc.just.play.last.war.common.connection;

/** 服务器连接配置。 */
public class ServerConfig {
    private final String host;

    private final int port;

    private final int retryInterval;

    private final int maxRetries;

    public ServerConfig(String host, int port) {
        this(host, port, 5000, 3);
    }

    public ServerConfig(String host, int port, int retryInterval, int maxRetries) {
        this.host = host;
        this.port = port;
        this.retryInterval = retryInterval;
        this.maxRetries = maxRetries;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public int getRetryInterval() {
        return retryInterval;
    }

    public int getMaxRetries() {
        return maxRetries;
    }
}
