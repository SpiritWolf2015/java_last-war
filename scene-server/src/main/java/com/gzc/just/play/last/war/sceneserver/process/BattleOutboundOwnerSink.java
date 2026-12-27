package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo;

/**
 * 出站回推在进程全局 actor 线程内的窄接口：命令只依赖本接口，SHALL NOT 直接依赖进程级编排服务。
 */
public interface BattleOutboundOwnerSink {

    /** 在 owner 线程内读取 guid 的网络索引。 */
    UserNetSnapshot queryUserNetSnapshotInOwnerThread(long guid);

    /** 在 owner 线程内按 gsid 取 Gate 连接信息。 */
    GateServerInfo getGateServerInOwnerThread(int gsid);

    /** 在 owner 线程内向 Gate channel 下发回包。 */
    void sendToGateServerInOwnerThread(Channel channel, int msgId, byte[] payload);
}
