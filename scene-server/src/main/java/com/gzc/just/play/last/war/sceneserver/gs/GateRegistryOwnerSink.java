package com.gzc.just.play.last.war.sceneserver.gs;

import io.netty.channel.Channel;

/**
 * GS 连接索引在进程全局 actor 线程内的窄接口：命令只依赖本接口，SHALL NOT 直接依赖上层 service 契约。
 */
public interface GateRegistryOwnerSink {

    /** 在 owner 线程内完成 Gate 注册，返回是否成功。 */
    boolean registerGateServerInOwnerThread(Channel channel, int gsid, String pwd);

    /** 在 owner 线程内按 channel 判空后清理 Gate 路由。 */
    void removeGateServerInOwnerThread(Channel channel);

    /** 在 owner 线程内执行连接巡检。 */
    void checkConnectionsInOwnerThread();

    /** 在 owner 线程内按 channel 反查 Gate 连接信息。 */
    GateServerInfo getGateServerByChannelInOwnerThread(Channel channel);
}
