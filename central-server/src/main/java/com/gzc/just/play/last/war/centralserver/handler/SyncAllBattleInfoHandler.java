package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 处理 Scene(SS) -> Central(CS) 的 SyncAllBattleInfo (SSToCS, msgId=8229)。
 *
 * <p>对齐 C++ {@code CSSBattleMgr::PostMsgToCS_SyncAllBattleInfo}
 * 与 {@code CCSBattleMgr::OnMsgFromSS_AllBattleInfo}：SS 在（重）连后上报
 * {@code playbattle}（仅进行中的战斗）与 {@code maxbattleid}（见过的最大 battleId），
 * 由 CS 续号并清理孤儿战斗。</p>
 *
 * <p>本类只做反序列化与单行委托，业务由 {@link BattleReconciliationService} 承接。</p>
 */
@MessageHandler(name = "SyncAllBattleInfoHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class SyncAllBattleInfoHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SyncAllBattleInfoHandler.class);

    @Autowired(required = false)
    private BattleReconciliationService battleReconciliationService;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof SSToCS.SyncAllBattleInfo msg)) {
            LOGGER.warn("Unexpected message type for SyncAllBattleInfo: {}",
                message != null ? message.getClass() : "null");
            return;
        }

        long maxBattleId = msg.hasMaxbattleid() ? msg.getMaxbattleid() : 0L;
        // 对齐 C++ piSSInfo->GetSSID()：上报方身份决定孤儿清理的归属范围
        Integer reporterSsid = SceneServerIdentity.readSsid(ctx != null ? ctx.channel() : null);
        LOGGER.info("Received SyncAllBattleInfo from Scene: playing={}, maxBattleId={}, ssId={}, remote={}",
            msg.getPlaybattleCount(),
            maxBattleId,
            reporterSsid,
            ctx != null && ctx.channel() != null ? ctx.channel().remoteAddress() : null);

        battleReconciliationService.reconcile(msg.getPlaybattleList(), maxBattleId, reporterSsid);
    }

    @Override
    public int getMessageId() {
        return SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo_VALUE;
    }

    @Override
    public String getName() {
        return "SyncAllBattleInfoHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
