package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * AskEnterBattle 入站命令：把 guid 反查与消息分发投递到进程全局 actor 线程执行。
 */
public class AskEnterBattleCommand implements ProcessGlobalCommand {

    /** 承载入站分发的窄接口。 */
    private final AskEnterBattleOwnerSink sink;

    /** 战斗 ID。 */
    private final long battleId;

    /** Gate 服务器 ID。 */
    private final Integer gsid;

    /** 客户端网络 ID。 */
    private final int gcNetId;

    /** 原始消息字节。 */
    private final byte[] messageBytes;

    /** Netty 连接上下文。 */
    private final ChannelHandlerContext ctx;

    public AskEnterBattleCommand(AskEnterBattleOwnerSink sink, long battleId, Integer gsid, int gcNetId,
        byte[] messageBytes, ChannelHandlerContext ctx) {
        this.sink = sink;
        this.battleId = battleId;
        this.gsid = gsid;
        this.gcNetId = gcNetId;
        this.messageBytes = messageBytes;
        this.ctx = ctx;
    }

    @Override
    public void execute() {
        sink.handleAskEnterBattleInOwnerThread(battleId, gsid, gcNetId, messageBytes, ctx);
    }
}
