package com.gzc.just.play.last.war.sceneserver.process;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.protobuf.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;

/**
 * 整场广播命令：把按 gsid 聚合下发投递到进程全局 actor 线程执行。
 */
public class BroadcastToBattleCommand implements ProcessGlobalCommand {

    private static final Logger LOGGER = LoggerFactory.getLogger(BroadcastToBattleCommand.class);

    /** 承载网络索引读的窄接口。 */
    private final BattleOutboundOwnerSink sink;

    /** 本场战斗元数据。 */
    private final BattleInfo battle;

    /** 待下发消息。 */
    private final Message msg;

    /** 用户网络信息有效性判定服务，由创建者传入。 */
    private final UserNetInfoService userNetInfoService;

    /** 客户端消息 ID。 */
    private final int otherMsgId;

    public BroadcastToBattleCommand(BattleOutboundOwnerSink sink,
        BattleInfo battle, Message msg, int otherMsgId, UserNetInfoService userNetInfoService) {
        this.userNetInfoService = userNetInfoService;
        this.sink = sink;
        this.battle = battle;
        this.msg = msg;
        this.otherMsgId = otherMsgId;
    }

    @Override
    public void execute() {
        if (battle == null) {
            return;
        }

        String msgStr = new String(msg.toByteArray(), StandardCharsets.ISO_8859_1);

        // 对齐 C++：回推只依赖 guid -> (gsid,gcnid) + GateServerManager(gsid->channel)
        Map<Integer, List<SSToGS.OrderPostToGC.UserNetInfo>> byGsid = new HashMap<>();
        int missingNetInfo = 0;

        for (BattleUserInfo u : battle.getPlayerInfos().values()) {
            if (u == null) {
                continue;
            }
            long guid = u.getUserId();

            UserNetSnapshot netInfo = sink.queryUserNetSnapshotInOwnerThread(guid);
            if (!userNetInfoService.isValidSnapshot(netInfo)) {
                missingNetInfo++;
                continue;
            }

            int gateServerId = netInfo.getGateServerId();
            int gameClientNetId = netInfo.getGameClientNetId();

            var infos = byGsid.get(gateServerId);
            if (infos == null) {
                infos = new ArrayList<>();
                byGsid.put(gateServerId, infos);
            }
            infos.add(SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGsid(gateServerId)
                .setGcnid(gameClientNetId)
                .build());
        }

        int sentGsCount = 0;
        int sentGsUsers = 0;

        for (var entry : byGsid.entrySet()) {
            int gsid = entry.getKey();
            var users = entry.getValue();
            if (users == null || users.isEmpty()) {
                continue;
            }

            var gsInfo = sink.getGateServerInOwnerThread(gsid);
            if (gsInfo == null || gsInfo.getChannel() == null || !gsInfo.getChannel().isActive()) {
                continue;
            }

            var order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addAllUsernetinfo(users)
                .setOthermsgid(otherMsgId)
                .setOthermsg(msgStr)
                .build();

            sink.sendToGateServerInOwnerThread(gsInfo.getChannel(),
                SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
                order.toByteArray());
            sentGsCount++;
            sentGsUsers += users.size();
        }

        if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE
            || otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE
            || otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE) {
            LOGGER.info(
                "[BATTLE_FLOW] broadcastToBattle: battleId={}, otherMsgId={}, usersTotal={}, gsTargets={}, gsUsers={}, missingNetInfo={}",
                battle.getBattleId(), otherMsgId, battle.getPlayerInfos().size(), sentGsCount, sentGsUsers,
                missingNetInfo);
        }
    }
}
