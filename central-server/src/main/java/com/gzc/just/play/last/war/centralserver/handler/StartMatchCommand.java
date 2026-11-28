package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 把开始匹配请求收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>{@link ReportGCMsgHandler} 只做反序列化与命令投递；匹配态写入 SHALL 在本命令的
 * {@link #run()} 内完成，避免连接虚拟线程与全局 actor 并发写 {@code matchPlayers}。</p>
 */
public class StartMatchCommand implements Runnable {

    private final MatchmakingService matchmakingService;

    private final int nsid;

    private final GCToCS.AskStartMatch msg;

    private final ChannelHandlerContext gateCtx;

    /**
     * 构造开始匹配命令。
     *
     * @param matchmakingService 匹配服务
     * @param nsid Gate 连接 id
     * @param msg 开始匹配请求
     * @param gateCtx Gate 连接上下文
     */
    public StartMatchCommand(MatchmakingService matchmakingService, int nsid,
        GCToCS.AskStartMatch msg, ChannelHandlerContext gateCtx) {
        this.matchmakingService = matchmakingService;
        this.nsid = nsid;
        this.msg = msg;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        matchmakingService.handleStartMatch(nsid, msg, gateCtx);
    }
}
