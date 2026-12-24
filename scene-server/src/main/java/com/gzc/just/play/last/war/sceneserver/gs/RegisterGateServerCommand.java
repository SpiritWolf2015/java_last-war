package com.gzc.just.play.last.war.sceneserver.gs;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * Gate 注册命令：把注册判定与路由表写入投递到进程全局 actor 线程执行。
 */
public class RegisterGateServerCommand implements ProcessGlobalCommand {

    private static final Logger LOGGER = LoggerFactory.getLogger(RegisterGateServerCommand.class);

    /** 承载注册逻辑的窄接口。 */
    private final GateRegistryOwnerSink sink;

    /** 待注册连接。 */
    private final Channel channel;

    /** Gate 服务器 ID。 */
    private final int gsid;

    /** 注册密码。 */
    private final String pwd;

    public RegisterGateServerCommand(GateRegistryOwnerSink sink, Channel channel, int gsid, String pwd) {
        this.sink = sink;
        this.channel = channel;
        this.gsid = gsid;
        this.pwd = pwd;
    }

    @Override
    public void execute() {
        boolean ok = sink.registerGateServerInOwnerThread(channel, gsid, pwd);
        if (!ok) {
            LOGGER.warn("GateServer register rejected: gsid={}, remote={}", gsid, channel.remoteAddress());
            channel.close();
            return;
        }
        LOGGER.info("GateServer registered: gsid={}, remote={}", gsid, channel.remoteAddress());
    }
}
