package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

/**
 * ReportGCMsg 入站分发在进程全局 actor 线程内的窄接口：命令只依赖本接口。
 */
public interface ReportGCMsgOwnerSink {

    /** 在 owner 线程内完成 ReportGCMsg 的整条分发链。 */
    void handleReportGCMsgInOwnerThread(int nsid, int otherMsgId, byte[] otherMsgBytes,
        ChannelHandlerContext ctx);
}
