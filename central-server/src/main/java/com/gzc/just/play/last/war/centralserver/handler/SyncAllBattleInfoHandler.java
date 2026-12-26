package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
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
 * <p>本类只做反序列化与上报方身份解析，再投递 {@link SyncAllBattleInfoCommand}；
 * 对账写入由 {@link BattleReconciliationService} 在全局 actor 线程内完成。</p>
 */
@MessageHandler(name = "SyncAllBattleInfoHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class SyncAllBattleInfoHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SyncAllBattleInfoHandler.class);

    private BattleReconciliationService battleReconciliationService;

    private DispatchCommandSink commandSink;

    /**
     * 由启动壳在图初始化后显式注入依赖。
     *
     * @param battleReconciliationService 对账业务服务
     * @param commandSink 把命令送入全局 actor 队列的窄回调
     */
    public void configure(BattleReconciliationService battleReconciliationService,
        DispatchCommandSink commandSink) {
        this.battleReconciliationService = battleReconciliationService;
        this.commandSink = commandSink;
    }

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

        // 续号与孤儿清理 SHALL 在 owner 线程内完成
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SyncAllBattleInfoCommand(battleReconciliationService,
            msg.getPlaybattleList(), maxBattleId, reporterSsid));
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
