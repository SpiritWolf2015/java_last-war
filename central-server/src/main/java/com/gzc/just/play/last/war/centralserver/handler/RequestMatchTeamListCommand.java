package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 把请求匹配队伍列表收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>{@link ReportGCMsgHandler} 只做反序列化与命令投递；匹配态写入 SHALL 在本命令的
 * {@link #run()} 内完成，避免连接虚拟线程与全局 actor 并发写 {@code matchPlayers}。</p>
 */
public class RequestMatchTeamListCommand implements Runnable {

    private final MatchmakingService matchmakingService;

    private final int nsid;

    private final GCToCS.RequestMatchTeamList msg;

    private final ChannelHandlerContext gateCtx;

    /**
     * 构造请求匹配队伍列表命令。
     *
     * @param matchmakingService 匹配服务
     * @param nsid Gate 连接 id
     * @param msg 请求匹配队伍列表消息
     * @param gateCtx Gate 连接上下文
     */
    public RequestMatchTeamListCommand(MatchmakingService matchmakingService, int nsid,
        GCToCS.RequestMatchTeamList msg, ChannelHandlerContext gateCtx) {
        this.matchmakingService = matchmakingService;
        this.nsid = nsid;
        this.msg = msg;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        matchmakingService.handleRequestMatchTeamList(nsid, msg, gateCtx);
    }
}
