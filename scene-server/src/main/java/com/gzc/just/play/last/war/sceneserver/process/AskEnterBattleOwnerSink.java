package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

/**
 * AskEnterBattle 入站分发在进程全局 actor 线程内的窄接口：命令只依赖本接口。
 */
public interface AskEnterBattleOwnerSink {

    /** 在 owner 线程内按 (gsid,gcNetId) 反查 guid 并完成 AskEnterBattle 分发。 */
    void handleAskEnterBattleInOwnerThread(long battleId, Integer gsid, int gcNetId, byte[] messageBytes,
        ChannelHandlerContext ctx);
}
