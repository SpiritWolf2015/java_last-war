package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.service.GuideLoginService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;

/**
 * 把 8193 登录分支整段动作链收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>顶号判定、用户状态写入、身份解析与教学进度下发 SHALL 全部在本命令的 {@link #run()} 内完成，
 * SHALL NOT 在连接线程读写注册表，SHALL NOT 在 owner 线程内绕行第二层命令。</p>
 */
public class GuideLoginCommand implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideLoginCommand.class);

    private final GuideLoginService guideLoginService;

    private final UserStatusService userStatusService;

    private final GCToCS.Login login;

    private final int nsid;

    private final ChannelHandlerContext gateCtx;

    /** 构造登录期教学进度命令。 */
    public GuideLoginCommand(GuideLoginService guideLoginService, UserStatusService userStatusService,
        GCToCS.Login login, int nsid, ChannelHandlerContext gateCtx) {
        this.guideLoginService = guideLoginService;
        this.userStatusService = userStatusService;
        this.login = login;
        this.nsid = nsid;
        this.gateCtx = gateCtx;
    }

    @Override
    public void run() {
        if (guideLoginService != null
            && guideLoginService.rejectGuideBattleRelogin(login.getName(), nsid, gateCtx)) {
            LOGGER.warn("Guide battle relogin rejected for nsid {}", nsid);
            return;
        }
        userStatusService.handleUserLogin(nsid, login, gateCtx);
        if (guideLoginService != null) {
            Long userId = userStatusService.resolveUserIdByNsid(nsid);
            if (userId != null && userId > 0) {
                guideLoginService.postCurrentGuideSteps(userId, nsid, gateCtx);
            }
        }
    }
}
