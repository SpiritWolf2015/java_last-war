package com.gzc.just.play.last.war.common.connection;

/** 服务器类型枚举。 */
public enum ConnectionServerType {
    GATE_SERVER("gate", 8002), LOGIN_SERVER("login", 8003), BALANCE_SERVER("balance",
        8004), CENTRAL_SERVER("central", 8001), SCENE_SERVER("scene", 8005);

    private final String name;

    private final int defaultPort;

    ConnectionServerType(String name, int defaultPort) {
        this.name = name;
        this.defaultPort = defaultPort;
    }

    public String getName() {
        return name;
    }

    public int getDefaultPort() {
        return defaultPort;
    }
}
