package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleActorRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.manager.NetMessage;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;

/**
 * 消息入站能力的 L0 承载者：把 {@link BattleMessageGateway} 的 2 个方法与消息处理实现体
 * 从 {@code BattleSession} 迁出。
 *
 * <p>阶段 B 第一批：承载者由 {@code BattleAssembler} 装配，SHALL NOT 反向依赖
 * {@code BattleSession}。{@code BattleActorRuntime} 是框架 command 通道（不在编译期图里），
 * {@code BattleMessageRouter} 由 {@code BattleSessionRuntimeFactory} 经
 * {@code setBattleMessageRouter(...)} 运行时注入。行为逐字保持：诊断日志、同步 / 异步
 * 分支、router 空值丢弃与异常兜底。
 */
@BattleScope
public class BattleMessageGatewayImpl implements BattleMessageGateway, InBattleController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleMessageGatewayImpl.class);

    private final BattleActorRuntime actorRuntime;

    private final BattlePlayerMembershipService playerMembershipService;

    private final long battleId;

    private BattleMessageRouter battleMessageRouter;

    /**
     * 由装配器注入本场战斗唯一的运行依赖。
     *
     * @param actorRuntime battle 虚拟线程运行时
     * @param playerMembershipService 玩家成员表（仅诊断日志）
     * @param battleId 战斗 ID（仅日志）
     */
    @Inject
        public BattleMessageGatewayImpl(BattleActorRuntime actorRuntime,
        BattlePlayerMembershipService playerMembershipService, BattleSeed seed) {
        this(actorRuntime, playerMembershipService, seed.getBattleId());
    }

    public BattleMessageGatewayImpl(BattleActorRuntime actorRuntime,
        BattlePlayerMembershipService playerMembershipService, long battleId) {
        this.actorRuntime = actorRuntime;
        this.playerMembershipService = playerMembershipService;
        this.battleId = battleId;
    }

    /** 注入本场消息路由器；由根对象的 setter 转发，保持调用方零改动。 */
    public void setBattleMessageRouter(BattleMessageRouter battleMessageRouter) {
        this.battleMessageRouter = battleMessageRouter;
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        return submitMessage(playerId, messageId, messageBytes, null);
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        // 强 A 形态：玩家入场可能通过 command 异步生效（避免外线程直接写 membership service）。
        // 因此这里不再以 containsPlayer 作为“拒收条件”，仅作为诊断信息。
        if (!playerMembershipService.containsPlayer(playerId) && LOGGER.isDebugEnabled()) {
            LOGGER.debug("Player {} not yet in battle {} players membership, but message accepted: {}",
                playerId, battleId, messageId);
        }

        if (actorRuntime.isRunning() && actorRuntime.isInBattleThread()) {
            processBattleMessage(new NetMessage(playerId, messageId, messageBytes, ctx));
            return true;
        }

        boolean accepted = actorRuntime.submitMessage(playerId, messageId, messageBytes, ctx);
        if (accepted && LOGGER.isDebugEnabled()) {
            LOGGER.debug("Submitted message {} from player {} to battle {} queue size: {}",
                messageId, playerId, battleId, actorRuntime.getMessageQueueSize());
        }
        return accepted;
    }

    /** 在 owner 线程内处理单条消息：null 校验 + 异常兜底，行为与抽取前逐字一致。 */
    public void processBattleMessage(NetMessage message) {
        long playerId = message.getPlayerId();
        int messageId = message.getMessageId();
        byte[] messageBytes = message.getMessageBytes();
        ChannelHandlerContext ctx = message.getCtx();

        if (battleMessageRouter == null) {
            LOGGER.error("No battleMessageRouter set, dropping message {} from player {} in battle {}",
                messageId, playerId, battleId);
            return;
        }
        try {
            battleMessageRouter.route(playerId, messageId, messageBytes, ctx);
        } catch (Exception e) {
            LOGGER.error("Error processing message {} from player {} in battle {}",
                messageId, playerId, battleId, e);
        }
    }
}
