package com.gzc.just.play.last.war.robotclient;

/**
 * 服务器配置
 */
public class ServerConfig {
    private String host = "127.0.0.1";

    private int port = 31001;

    public ServerConfig() {
    }

    public ServerConfig(String host, int port) {
        this.host = host;
        this.port = port;
    }

    // Getter 与 Setter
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
}
