package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.centralserver.service.GuideLoginService;

/**
 * 把登录期教学进度加载与下发收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>照 {@link GuideBattleCommand} 形态：{@code ReportGCMsgHandler} 只做反序列化、
 * 身份解析与顶号判定，进度状态读写与 300 下发 SHALL 全部在本命令的 {@link #run()} 内完成。</p>
 */
public class GuideLoginCommand implements Runnable {

    private final GuideLoginService guideLoginService;

    private final long userId;

    private final int nsid;

    private final ChannelHandlerContext gateCtx;

    /**
     * 构造登录期教学进度命令。
     *
     * @param guideLoginService 登录期教学进度服务
     * @param userId 玩家 id
     * @param nsid Gate 连接 id
     * @param gateCtx Gate 连接上下文
     */
    public GuideLoginCommand(GuideLoginService guideLoginService, long userId, int nsid,
        ChannelHandlerContext gateCtx) {
        this.guideLoginService = guideLoginService;
        this.userId = userId;
        this.nsid = nsid;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        guideLoginService.postCurrentGuideSteps(userId, nsid, gateCtx);
    }
}
