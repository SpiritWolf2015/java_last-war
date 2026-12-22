package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.centralserver.service.GuideStepCompService;

/**
 * 把引导步骤完成收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>照 {@link GuideLoginCommand} 形态：{@code ReportGCMsgHandler} 只做反序列化、
 * 身份解析与投递，进度追加与失败回包 SHALL 全部在本命令的 {@link #run()} 内完成。</p>
 */
public class GuideStepCompCommand implements Runnable {

    private final GuideStepCompService guideStepCompService;

    private final long userId;

    private final int nsid;

    private final int guidepart;

    private final boolean bcomp;

    private final ChannelHandlerContext gateCtx;

    /**
     * 构造步骤完成命令。
     *
     * @param guideStepCompService 步骤完成服务
     * @param userId 玩家 id
     * @param nsid Gate 连接 id
     * @param guidepart 已完成的任务 id
     * @param bcomp 是否追加结束标记
     * @param gateCtx Gate 连接上下文
     */
    public GuideStepCompCommand(GuideStepCompService guideStepCompService, long userId, int nsid,
        int guidepart, boolean bcomp, ChannelHandlerContext gateCtx) {
        this.guideStepCompService = guideStepCompService;
        this.userId = userId;
        this.nsid = nsid;
        this.guidepart = guidepart;
        this.bcomp = bcomp;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        guideStepCompService.completeStep(userId, nsid, guidepart, bcomp, gateCtx);
    }
}
