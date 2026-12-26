package com.gzc.just.play.last.war.common.connection;

import java.util.function.Function;

/** 连接失败回调：委托宿主进入 BACKOFF 并排期重试。 */
public class ConnectFailureFunction implements Function<Throwable, Void> {
    private final ServerConnectionManager host;

    private final ConnectionServerType serverType;

    private final ConnectionFsm fsm;

    private final ServerConfig config;

    public ConnectFailureFunction(ServerConnectionManager host, ConnectionServerType serverType,
        ConnectionFsm fsm, ServerConfig config) {
        this.host = host;
        this.serverType = serverType;
        this.fsm = fsm;
        this.config = config;
    }

    @Override
    public Void apply(Throwable throwable) {
        host.onConnectFailure(serverType, fsm, config);
        return null;
    }
}
