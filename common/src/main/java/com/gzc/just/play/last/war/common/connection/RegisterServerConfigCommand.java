package com.gzc.just.play.last.war.common.connection;

import java.util.function.Consumer;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 服务器连接配置注册命令：把 Nacos 订阅回调线程上的写收口到连接状态 owner 线程。 */
public class RegisterServerConfigCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final ServerConfig config;

    private final Consumer<Channel> onConnected;

    /** 构造命令。 */
    public RegisterServerConfigCommand(ServerConnectionStateSink sink,
        ConnectionServerType serverType,
        ServerConfig config,
        Consumer<Channel> onConnected) {
        this.sink = sink;
        this.serverType = serverType;
        this.config = config;
        this.onConnected = onConnected;
    }

    @Override
    public void execute() {
        sink.registerConfigInOwnerThread(serverType, config, onConnected);
    }
}
