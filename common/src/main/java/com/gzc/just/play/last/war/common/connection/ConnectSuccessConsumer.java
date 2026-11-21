package com.gzc.just.play.last.war.common.connection;

import java.util.function.Consumer;

import io.netty.channel.Channel;

/** 连接成功回调：委托宿主复位失败计数并触发 onConnected。 */
public class ConnectSuccessConsumer implements Consumer<Channel> {
    private final ServerConnectionManager host;

    private final ConnectionServerType serverType;

    private final ConnectionFsm fsm;

    public ConnectSuccessConsumer(ServerConnectionManager host, ConnectionServerType serverType,
        ConnectionFsm fsm) {
        this.host = host;
        this.serverType = serverType;
        this.fsm = fsm;
    }

    @Override
    public void accept(Channel channel) {
        host.onConnectSuccess(serverType, fsm, channel);
    }
}
