package com.gzc.just.play.last.war.sceneserver.battle.processor;

import java.nio.charset.StandardCharsets;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

/**
 * 战斗内消息回包工具（controller 层出站协议适配）。
 *
 * <p>从原消息处理器的回包逻辑拆出，严格按 guid -> (gsid,gcnid) + gsid->channel
 * 路由，不依赖入站 ctx。进程级依赖经 {@code ProcessSingletonSeed} 在构造期显式传入。
 */
public final class BattleMessageOutbound implements InBattleController {

    private final UserNetInfoService userNetInfoService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleMessageOutbound.class);

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    private final GateServerManager gateServerManager;

    @Inject
    public BattleMessageOutbound(EnhancedBattleSessionManager enhancedBattleSessionManager,
        GateServerManager gateServerManager, UserNetInfoService userNetInfoService) {
        this.userNetInfoService = userNetInfoService;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.gateServerManager = gateServerManager;
    }

    /** 按 guid 的路由信息把一条下行消息交给 Gate 转发。 */
    public boolean sendToUser(long guid, int otherMsgId, byte[] payload) {
        if (payload == null) {
            payload = new byte[0];
        }
        var netInfo = enhancedBattleSessionManager.queryUserNetSnapshot(guid);
        if (!userNetInfoService.isValidSnapshot(netInfo)) {
            LOGGER.warn("sendToUser failed: missing netInfo for guid={} otherMsgId={}", guid, otherMsgId);
            return false;
        }
        var gsInfo = gateServerManager.getGateServer(netInfo.getGateServerId());
        if (gsInfo == null || gsInfo.getChannel() == null || !gsInfo.getChannel().isActive()) {
            LOGGER.warn("sendToUser failed: gate channel not active for guid={} gateServerId={} otherMsgId={}", guid,
                netInfo.getGateServerId(), otherMsgId);
            return false;
        }
        String msgStr = new String(payload, StandardCharsets.ISO_8859_1);
        var order = SSToGS.OrderPostToGC.newBuilder()
            .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
            .addUsernetinfo(SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGsid(netInfo.getGateServerId())
                .setGcnid(netInfo.getGameClientNetId())
                .build())
            .setOthermsgid(otherMsgId)
            .setOthermsg(msgStr)
            .build();
        NetUtils.sendMsg(gsInfo.getChannel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
        return true;
    }

    public void sendReconnectInfo(long guid, GSToGC.NotifyReconnectInfo reconnectInfo) {
        if (reconnectInfo == null) {
            return;
        }
        sendToUser(guid, GSToGC.MsgID.eMsgToGCFromCS_NotifyReconnectInfo_VALUE, reconnectInfo.toByteArray());
    }

    public void sendHeroList(long guid, GSToGC.HeroList heroList) {
        if (heroList == null) {
            return;
        }
        sendToUser(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList_VALUE, heroList.toByteArray());
    }

    public void sendBattleStateChange(long guid, GSToGC.BattleStateChange stateChange) {
        if (stateChange == null) {
            return;
        }
        sendToUser(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE, stateChange.toByteArray());
    }

    public void sendAskRet(long guid, int askId, int errorCode) {
        try {
            GSToGC.AskRet askRet = GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(askId)
                .setErrorcode(errorCode)
                .build();
            sendToUser(guid, GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE, askRet.toByteArray());
        } catch (Exception e) {
            LOGGER.error("Failed to build/send AskRet", e);
        }
    }
}
