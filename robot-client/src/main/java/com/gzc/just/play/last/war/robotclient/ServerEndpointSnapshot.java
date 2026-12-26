package com.gzc.just.play.last.war.robotclient;

/** 服务器地址不可变快照，仅在 robot 全局 actor 线程内构造与读取。 */
public class ServerEndpointSnapshot {

    private final String loginHost;

    private final int loginPort;

    private final String gateHost;

    private final int gatePort;

    /**
     * @param loginHost 登录服地址
     * @param loginPort 登录服端口
     * @param gateHost 网关服地址
     * @param gatePort 网关服端口
     */
    public ServerEndpointSnapshot(String loginHost, int loginPort, String gateHost, int gatePort) {
        this.loginHost = loginHost;
        this.loginPort = loginPort;
        this.gateHost = gateHost;
        this.gatePort = gatePort;
    }

    /** @return 登录服地址 */
    public String getLoginHost() {
        return loginHost;
    }

    /** @return 登录服端口 */
    public int getLoginPort() {
        return loginPort;
    }

    /** @return 网关服地址 */
    public String getGateHost() {
        return gateHost;
    }

    /** @return 网关服端口 */
    public int getGatePort() {
        return gatePort;
    }
}
