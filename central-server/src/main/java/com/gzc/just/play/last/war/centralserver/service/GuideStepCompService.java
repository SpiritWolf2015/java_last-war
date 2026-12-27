package com.gzc.just.play.last.war.centralserver.service;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 引导步骤完成服务（移植 C++ {@code CCSUserMgr::OnMsgFromGC_AskCompCSGuideStep}，
 * {@code CentralServer/CSBattleMgr/CSUserMgr_GCGuideMsg.cpp:40-58}）。
 *
 * <p>以 {@code guidepart} 为 taskId、{@code bcomp} 为结束标记复用 F1
 * {@link GuideStepDao#appendTask(long, int, boolean)}；已存在或已结束时 SHALL 回
 * {@code GSToGC.AskRet(askid=8240, errorcode=ExistGuideTaskId)} 且不落库。
 * 成功只标脏，写回 SHALL 由 8231 消费侧触发（对齐 C++ DBPoster_UpdateUser 的时序）。</p>
 */
@Singleton
public class GuideStepCompService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public GuideStepCompService() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideStepCompService.class);

    private GuideStepDao guideStepDao;

    /**
     * 由启动壳显式注入进度仓储。
     *
     * @param guideStepDao 教学进度仓储
     */
    public void configure(GuideStepDao guideStepDao) {
        this.guideStepDao = guideStepDao;
    }

    /**
     * 处理一次步骤完成上报（SHALL 只在全局 actor 命令体内调用）。
     *
     * @param userId 玩家 id
     * @param nsid Gate 连接 id
     * @param guidepart 已完成的任务 id
     * @param bcomp 是否同时追加结束标记
     * @param gateCtx Gate 连接上下文
     */
    public void completeStep(long userId, int nsid, int guidepart, boolean bcomp,
        ChannelHandlerContext gateCtx) {
        if (guideStepDao.appendTask(userId, guidepart, bcomp)) {
            return;
        }
        sendAskRet(gateCtx, nsid, GuideProgressConsts.ERR_EXIST_GUIDE_TASK_ID);
    }

    /** 失败回包：C++ 原件 askid 为 8240（不是 8242），SHALL 逐字照抄。 */
    private void sendAskRet(ChannelHandlerContext gateCtx, int nsid, int errorCode) {
        if (gateCtx == null || gateCtx.channel() == null) {
            return;
        }
        sendToClient(gateCtx, nsid, GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE,
            GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(GuideProgressConsts.ASK_ID_GUIDE_BATTLE)
                .setErrorcode(errorCode)
                .build());
    }

    /** 统一经 CSToGS.OrderPostToGC(24581) 把 GS→GC 消息交给 Gate 转发。 */
    private void sendToClient(ChannelHandlerContext gateCtx, int nsid, int otherMsgId,
        com.google.protobuf.MessageLite message) {
        try {
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(otherMsgId)
                .setOthermsg(message.toByteString())
                .build();
            NetUtils.sendMsg(gateCtx.channel(), GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC, order);
        } catch (Exception e) {
            LOGGER.error("Failed to send client message, otherMsgId={}, nsid={}", otherMsgId, nsid, e);
        }
    }
}
