package com.gzc.just.play.last.war.centralserver.service;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.SendResultLogCallback;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 引导战结束回大厅状态下发（移植 C++ {@code CCSUserMgr::OnMsgFromSS_AskUserGoHall}，
 * {@code CentralServer/CSBattleMgr/CSUserMgr_SSMsg.cpp:65-91}）。
 *
 * <p>按 guid 解析 nsid 后 SHALL 依次下发 {@code BattleStateChange{state=finish}} 与
 * {@code {state=waiting}}；数值按 C++ / Unity 线格式（D5），SHALL NOT 用 Java proto 的
 * finish 枚举值（=4）。客户端下发经既有 {@code CSToGS.OrderPostToGC}(24581)。
 * {@code ResetPingTimer()} 无 Java 等价，SHALL NOT 自造心跳包（见【待确认】3）。</p>
 */
@Singleton
public class AskUserGoHallService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public AskUserGoHallService() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(AskUserGoHallService.class);

    private UserStatusService userStatusService;

    private CentralServerConnector centralServerConnector;

    /**
     * 由启动壳显式注入全部进程级业务依赖。
     *
     * @param userStatusService 用户状态服务
     * @param centralServerConnector 中心服连接器（CS→GS 下发通道）
     */
    public void configure(UserStatusService userStatusService,
        CentralServerConnector centralServerConnector) {
        this.userStatusService = userStatusService;
        this.centralServerConnector = centralServerConnector;
    }

    /**
     * 处理一条 8226 请求（SHALL 只在全局 actor 命令链内调用）。
     *
     * @param guid 玩家 id
     */
    public void onAskUserGoHall(long guid) {
        Integer nsid = userStatusService.resolveNsidByUserId(guid);
        if (nsid == null) {
            LOGGER.warn("[GUIDE_GO_HALL] Skip downlink because nsid is null, guid={}", guid);
            return;
        }
        sendBattleStateChange(nsid, GuideProgressConsts.BATTLE_STATE_FINISH_VALUE);
        sendBattleStateChange(nsid, GuideProgressConsts.BATTLE_STATE_WAITING_VALUE);
    }

    private void sendBattleStateChange(Integer nsid, int state) {
        GSToGC.BattleStateChange msg = GSToGC.BattleStateChange.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
            .setState(state)
            .build();
        sendToGate(nsid, msg);
    }

    /** 统一经 CSToGS.OrderPostToGC(24581) 把 GS→GC 消息交给 Gate 转发。 */
    private void sendToGate(Integer nsid, com.google.protobuf.MessageLite message) {
        if (nsid == null) {
            LOGGER.warn("[GUIDE_GO_HALL] Skip downlink because nsid is null");
            return;
        }
        try {
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE)
                .setOthermsg(message.toByteString())
                .build();
            centralServerConnector.getConnectionManager().trySendMsg(
                ConnectionServerType.GATE_SERVER, GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC, order,
                new SendResultLogCallback(LOGGER, null,
                    "[GUIDE_GO_HALL] Failed to send client message, nsid={}", nsid));
        } catch (Exception e) {
            LOGGER.error("[GUIDE_GO_HALL] Failed to send client message, nsid={}", nsid, e);
        }
    }
}
