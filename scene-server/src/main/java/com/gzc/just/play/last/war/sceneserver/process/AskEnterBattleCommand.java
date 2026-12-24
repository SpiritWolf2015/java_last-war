package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.sceneserver.gs.GateRegistryOwnerSink;

/**
 * AskEnterBattle 入站命令：把 guid 反查与消息分发投递到进程全局 actor 线程执行。
 */
public class AskEnterBattleCommand implements ProcessGlobalCommand {

    /** 承载入站分发的窄接口。 */
    private final AskEnterBattleOwnerSink sink;

    /** 战斗 ID。 */
    private final long battleId;

    /** 承载 GS 连接索引读的窄接口。 */
    private final GateRegistryOwnerSink gateSink;

    /** 客户端网络 ID。 */
    private final int gcNetId;

    /** 原始消息字节。 */
    private final byte[] messageBytes;

    /** Netty 连接上下文。 */
    private final ChannelHandlerContext ctx;

    public AskEnterBattleCommand(AskEnterBattleOwnerSink sink, GateRegistryOwnerSink gateSink,
        long battleId, int gcNetId,
        byte[] messageBytes, ChannelHandlerContext ctx) {
        this.sink = sink;
        this.battleId = battleId;
        this.gateSink = gateSink;
        this.gcNetId = gcNetId;
        this.messageBytes = messageBytes;
        this.ctx = ctx;
    }

    @Override
    public void execute() {
        var gsInfo = gateSink != null && ctx != null && ctx.channel() != null
            ? gateSink.getGateServerByChannelInOwnerThread(ctx.channel()) : null;
        Integer gsid = gsInfo != null ? gsInfo.getServerId() : null;
        sink.handleAskEnterBattleInOwnerThread(battleId, gsid, gcNetId, messageBytes, ctx);
    }
}
