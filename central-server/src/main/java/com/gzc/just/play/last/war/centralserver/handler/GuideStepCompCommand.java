package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.service.GuideStepCompService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;

/**
 * 把引导步骤完成收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>身份解析与进度追加 SHALL 全部在本命令的 {@link #run()} 内完成，SHALL NOT 在连接线程读用户状态注册表，
 * SHALL NOT 在 owner 线程内绕行第二层命令。</p>
 */
public class GuideStepCompCommand implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideStepCompCommand.class);

    private final GuideStepCompService guideStepCompService;

    private final UserStatusService userStatusService;

    private final int nsid;

    private final int guidepart;

    private final boolean bcomp;

    private final ChannelHandlerContext gateCtx;

    /** 构造步骤完成命令。 */
    public GuideStepCompCommand(GuideStepCompService guideStepCompService,
        UserStatusService userStatusService, int nsid, int guidepart, boolean bcomp,
        ChannelHandlerContext gateCtx) {
        this.guideStepCompService = guideStepCompService;
        this.userStatusService = userStatusService;
        this.nsid = nsid;
        this.guidepart = guidepart;
        this.bcomp = bcomp;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        Long userId = userStatusService.resolveUserIdByNsid(nsid);
        if (userId == null || userId <= 0) {
            LOGGER.warn("Player nsid {} has no bound userId, reject comp guide step", nsid);
            return;
        }
        guideStepCompService.completeStep(userId, nsid, guidepart, bcomp, gateCtx);
    }
}
