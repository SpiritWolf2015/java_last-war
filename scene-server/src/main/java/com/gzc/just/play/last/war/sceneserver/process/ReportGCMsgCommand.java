package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * ReportGCMsg 入站命令：把整条转发消息分发链投递到进程全局 actor 线程执行。
 */
public class ReportGCMsgCommand implements ProcessGlobalCommand {

    /** 承载入站分发的窄接口。 */
    private final ReportGCMsgOwnerSink sink;

    /** 客户端网络 ID。 */
    private final int nsid;

    /** 转发消息 ID。 */
    private final int otherMsgId;

    /** 原始消息字节。 */
    private final byte[] otherMsgBytes;

    /** Netty 连接上下文。 */
    private final ChannelHandlerContext ctx;

    public ReportGCMsgCommand(ReportGCMsgOwnerSink sink, int nsid, int otherMsgId,
        byte[] otherMsgBytes, ChannelHandlerContext ctx) {
        this.sink = sink;
        this.nsid = nsid;
        this.otherMsgId = otherMsgId;
        this.otherMsgBytes = otherMsgBytes;
        this.ctx = ctx;
    }

    @Override
    public void execute() {
        sink.handleReportGCMsgInOwnerThread(nsid, otherMsgId, otherMsgBytes, ctx);
    }
}
