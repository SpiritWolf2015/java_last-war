package com.gzc.just.play.last.war.centralserver.service;

import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.config.cs.DevUnlockCfgManager;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 登录期教学进度服务（移植 C++ {@code CCSUser::PosUserCSCurtGuideSteps} 与
 * {@code CheckIfInGuideBattle}，
 * {@code CentralServer/CSBattleMgr/CSUserGuideFunc.cpp:13-48}、
 * {@code CSUserMgr_AskHandler.cpp:41-46/204-210}）。
 *
 * <p>顶号判定 SHALL 在既有登录流程之前执行且只读既有用户态；进度加载与下发 SHALL 只在
 * 全局 actor 命令体内执行。开发跳过分支 SHALL NOT 改内存进度串或写回。</p>
 */
@Singleton
public class GuideLoginService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public GuideLoginService() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideLoginService.class);

    private GuideStepDao guideStepDao;

    private DevUnlockCfgManager devUnlockCfgManager;

    private UserStatusService userStatusService;

    /**
     * 由启动壳显式注入全部进程级业务依赖。
     *
     * @param guideStepDao 教学进度仓储
     * @param devUnlockCfgManager 开发解锁开关配置
     * @param userStatusService 用户状态服务
     */
    public void configure(GuideStepDao guideStepDao, DevUnlockCfgManager devUnlockCfgManager,
        UserStatusService userStatusService) {
        this.guideStepDao = guideStepDao;
        this.devUnlockCfgManager = devUnlockCfgManager;
        this.userStatusService = userStatusService;
    }

    /**
     * 登录期顶号判定：教学战斗（Guide1）中的玩家 SHALL 拒绝另一次登录。
     *
     * @param name 账号名（对齐 C++ m_AllUserName2GUIDMap 的键）
     * @param nsid Gate 连接 id
     * @param gateCtx Gate 连接上下文
     * @return true 表示已回 AskRet 且 SHALL NOT 执行后续上线流程
     */
    public boolean rejectGuideBattleRelogin(String name, int nsid, ChannelHandlerContext gateCtx) {
        Long userId = userStatusService.resolveUserIdByName(name);
        if (userId == null || userId <= 0) {
            return false;
        }
        User user = userStatusService.getUserInfoObject(userId);
        if (user == null || user.getBattleInfo() == null) {
            return false;
        }
        UserBattleInfo battleInfo = user.getBattleInfo();
        if (battleInfo.getBattleId() > 0 && battleInfo.getBattleType() == BattleType.Guide1) {
            sendAskRet(gateCtx, nsid, GuideProgressConsts.ERR_GUIDE_USER_FORBIT);
            return true;
        }
        return false;
    }

    /** 加载并下发教学进度（SHALL 只在全局 actor 命令体内调用）。 */
    public void postCurrentGuideSteps(long userId, int nsid, ChannelHandlerContext gateCtx) {
        guideStepDao.loadSteps(userId);
        GSToGC.GuideCSStepInfo.Builder builder = GSToGC.GuideCSStepInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GuideResp);
        if (devUnlockCfgManager.isSkipGuide() || guideStepDao.isGuideEnd(userId)) {
            builder.setAllcomp(true);
        } else {
            builder.setAllcomp(false);
            List<Integer> taskIds = guideStepDao.completedTaskIds(userId);
            for (Integer taskId : taskIds) {
                builder.addTaskid(taskId);
            }
        }
        sendToClient(gateCtx, nsid, GuideProgressConsts.MSG_ID_GUIDE_RESP, builder.build());
        guideStepDao.flushChanged(userId);
    }

    /** 失败回包：GSToGC.AskRet(askid=8193)，对齐 C++ PostMsgToGC_AskReturn。 */
    private void sendAskRet(ChannelHandlerContext gateCtx, int nsid, int errorCode) {
        if (gateCtx == null || gateCtx.channel() == null) {
            return;
        }
        sendToClient(gateCtx, nsid, GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE,
            GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(GuideProgressConsts.ASK_ID_LOGIN)
                .setErrorcode(errorCode)
                .build());
    }

    /** 统一经 CSToGS.OrderPostToGC(24581) 把 GS→GC 消息交给 Gate 转发。 */
    private void sendToClient(ChannelHandlerContext gateCtx, int nsid, int otherMsgId,
        com.google.protobuf.MessageLite message) {
        if (gateCtx == null || gateCtx.channel() == null) {
            return;
        }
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
