package com.gzc.just.play.last.war.allinone.orchestration;

/**
 * all-in-one 编排的 5 个核心服务器类型及其 TCP 监听端口。
 *
 * <p>端口值与 {@code ServerConfig.xml} 的 {@code Xxx.server.port} 键保持单一来源一致，
 * 由 {@code AllInOneMultiServerWiringTest} 锁定；供 {@code ServerHealthChecker} 的
 * TCP 健康巡检连接与启动日志使用，SHALL NOT 在此另造一套端口映射。
 */
public enum ServerType {
    /**
     * 登录服务器
     */
    LOGIN_SERVER("login", 31001),

    /**
     * 网关服务器
     */
    GATE_SERVER("gate", 40001),

    /**
     * 场景服务器
     */
    SCENE_SERVER("scene", 50001),

    /**
     * 中央服务器
     */
    CENTRAL_SERVER("central", 60001),

    /**
     * 负载均衡服务器
     */
    BALANCE_SERVER("balance", 7001);

    private final String name;

    private final int port;

    ServerType(String name, int port) {
        this.name = name;
        this.port = port;
    }

    public String getName() {
        return name;
    }

    public int getPort() {
        return port;
    }
}
