package com.gzc.just.play.last.war.sceneserver.process;

import java.nio.charset.StandardCharsets;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;

/**
 * 单用户回推命令：把按 guid 路由下发投递到进程全局 actor 线程执行。
 */
public class SendToSingleUserCommand implements ProcessGlobalCommand {

    /** 承载网络索引读的窄接口。 */
    private final BattleOutboundOwnerSink sink;

    /** 用户 ID。 */
    private final long userId;

    /** 待下发消息。 */
    private final Message msg;

    /** 用户网络信息有效性判定服务，由创建者传入。 */
    private final UserNetInfoService userNetInfoService;

    /** 客户端消息 ID。 */
    private final int otherMsgId;

    public SendToSingleUserCommand(BattleOutboundOwnerSink sink,
        long userId, Message msg, int otherMsgId, UserNetInfoService userNetInfoService) {
        this.userNetInfoService = userNetInfoService;
        this.sink = sink;
        this.userId = userId;
        this.msg = msg;
        this.otherMsgId = otherMsgId;
    }

    @Override
    public void execute() {
        if (userId <= 0) {
            return;
        }
        UserNetSnapshot netInfo = sink.queryUserNetSnapshotInOwnerThread(userId);
        if (!userNetInfoService.isValidSnapshot(netInfo)) {
            return;
        }
        int gateServerId = netInfo.getGateServerId();
        var gsInfo = sink.getGateServerInOwnerThread(gateServerId);
        if (gsInfo == null || gsInfo.getChannel() == null || !gsInfo.getChannel().isActive()) {
            return;
        }
        String msgStr = new String(msg.toByteArray(), StandardCharsets.ISO_8859_1);
        var order = SSToGS.OrderPostToGC.newBuilder()
            .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
            .addUsernetinfo(SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGsid(gateServerId)
                .setGcnid(netInfo.getGameClientNetId())
                .build())
            .setOthermsgid(otherMsgId)
            .setOthermsg(msgStr)
            .build();
        sink.sendToGateServerInOwnerThread(gsInfo.getChannel(),
            SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
            order.toByteArray());
    }
}
