package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 把 FinishBattle 的战斗结算与下行响应收口到全局 actor 线程串行执行的具名命令。
 *
 * <p>替代 {@link FinishBattleHandler} 在连接虚拟线程上直接写 {@link BattleManager}：
 * 写入与 FinishBattleResponse 均在 command 内完成，保持「结算完成后才响应」的协议时序，
 * SHALL NOT 在连接虚拟线程上就地修改进程级战斗状态。
 */
public class FinishBattleCommand implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(FinishBattleCommand.class);

    private final BattleManager battleManager;

    private final SSToCS.FinishBattle finishBattle;

    private final ChannelHandlerContext ctx;

    /**
     * 构造结算命令。
     *
     * @param battleManager 进程级战斗状态中心
     * @param finishBattle Scene 上报的战斗结果
     * @param ctx 下行响应所用的连接上下文
     */
    public FinishBattleCommand(BattleManager battleManager, SSToCS.FinishBattle finishBattle,
        ChannelHandlerContext ctx) {
        this.battleManager = battleManager;
        this.finishBattle = finishBattle;
        this.ctx = ctx;
    }

    @Override
    public void run() {
        long battleId = finishBattle.hasBattleid() ? finishBattle.getBattleid() : -1L;
        int winGrpId = finishBattle.hasWinGrpID() ? finishBattle.getWinGrpID() : 0;
        boolean ok = battleManager.completeBattleFromSceneResult(finishBattle);

        LOGGER.info(
            "[BATTLE_FINISH] Received FinishBattle from Scene: battleId={}, winGrpId={}, userResults={}, ok={}, remote={}",
            battleId,
            winGrpId,
            finishBattle.getBattelUserDataListCount(),
            ok,
            ctx != null && ctx.channel() != null ? ctx.channel().remoteAddress() : null);

        sendFinishBattleResponse(battleId, ok);
    }

    private void sendFinishBattleResponse(long battleId, boolean ok) {
        if (ctx == null || ctx.channel() == null || !ctx.channel().isActive()) {
            LOGGER.warn("[BATTLE_FINISH] Skip FinishBattleResponse because channel is unavailable: battleId={}, ok={}",
                battleId, ok);
            return;
        }

        CSToSS.FinishBattleResponse response = CSToSS.FinishBattleResponse.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_FinishBattleResponse)
            .setBattleid(Math.max(0L, battleId))
            .setRst(ok)
            .build();
        try {
            // ctx.channel() 是 acceptor 侧连接，pipeline 只有 addNettyCodec，
            // SHALL 走写 ByteBuf 的 sendMsg，否则消息被静默丢弃。
            NetUtils.sendMsg(
                ctx.channel(),
                CSToSS.MsgId.eMsgToSSFromCS_FinishBattleResponse_VALUE,
                response);
        } catch (Exception e) {
            LOGGER.error("[BATTLE_FINISH] Failed to send FinishBattleResponse: battleId={}, ok={}", battleId, ok, e);
        }
    }
}
