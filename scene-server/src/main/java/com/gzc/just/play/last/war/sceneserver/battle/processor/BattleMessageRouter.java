package com.gzc.just.play.last.war.sceneserver.battle.processor;

import java.util.Map;
import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.di.GuideGcMessages;
import com.gzc.just.play.last.war.sceneserver.battle.di.GuideGsMessages;
import com.gzc.just.play.last.war.sceneserver.battle.di.NormalGcMessages;
import com.gzc.just.play.last.war.sceneserver.battle.di.NormalGsMessages;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 每场战斗的消息路由器（controller 层）：按战斗类型、来源命名空间与 msgId 三级查表分发。
 *
 * <p>注册表由 {@code BattleMessageRoutingModule} 以 Dagger multibinding 提供，绑定在
 * {@link BattleScope} 内，跨战斗不共享。未注册消息与归属歧义 SHALL 显式失败，
 * SHALL NOT 静默丢弃或采用「首个认领者」（A5）。
 */
@BattleScope
public class BattleMessageRouter implements InBattleController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleMessageRouter.class);

    private final long battleId;

    private final BattleInfo.BattleType battleType;

    private final Map<Integer, BattleMessageHandler> gcNormalHandlers;

    private final Map<Integer, BattleMessageHandler> gsNormalHandlers;

    private final Map<Integer, BattleMessageHandler> gcGuideHandlers;

    private final Map<Integer, BattleMessageHandler> gsGuideHandlers;

    @Inject
    public BattleMessageRouter(BattleSeed seed,
        @NormalGcMessages Map<Integer, BattleMessageHandler> gcNormalHandlers,
        @NormalGsMessages Map<Integer, BattleMessageHandler> gsNormalHandlers,
        @GuideGcMessages Map<Integer, BattleMessageHandler> gcGuideHandlers,
        @GuideGsMessages Map<Integer, BattleMessageHandler> gsGuideHandlers) {
        this.battleId = seed.getBattleId();
        this.battleType = seed.getBattleType();
        this.gcNormalHandlers = gcNormalHandlers;
        this.gsNormalHandlers = gsNormalHandlers;
        this.gcGuideHandlers = gcGuideHandlers;
        this.gsGuideHandlers = gsGuideHandlers;
    }

    /**
     * 把一条入站消息路由到唯一处理器。
     *
     * @param playerId     玩家 guid
     * @param messageId    消息 ID
     * @param messageBytes protobuf 载荷
     * @param ctx          Netty 通道上下文
     * @throws IllegalArgumentException 该 msgId 未注册登记
     * @throws IllegalStateException   同一命名空间内出现归属歧义
     * @throws Exception               处理器解析或委托失败
     */
    public void route(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) throws Exception {
        BattleMessageHandler handler = resolve(messageId);
        if (handler == null) {
            // 未登记时无法判定消息本该属于哪个命名空间，故列出已检索的全部来源命名空间，保证错误可定位。
            String detail = String.format(
                "Unregistered battle message: battleId=%d msgId=%d namespaces=[GC,GS]", battleId, messageId);
            LOGGER.error(detail);
            throw new IllegalArgumentException(detail);
        }
        handler.handle(playerId, messageId, messageBytes, ctx);
    }

    private BattleMessageHandler resolve(int messageId) {
        if (isGuideBattle()) {
            BattleMessageHandler guideHandler = lookup(gcGuideHandlers, gsGuideHandlers, messageId);
            if (guideHandler != null) {
                return guideHandler;
            }
        }
        return lookup(gcNormalHandlers, gsNormalHandlers, messageId);
    }

    private BattleMessageHandler lookup(Map<Integer, BattleMessageHandler> gcHandlers,
        Map<Integer, BattleMessageHandler> gsHandlers,
        int messageId) {
        BattleMessageHandler gcHandler = gcHandlers.get(messageId);
        BattleMessageHandler gsHandler = gsHandlers.get(messageId);
        if (gcHandler != null && gsHandler != null) {
            throw new IllegalStateException(String.format(
                "Ambiguous battle message ownership: battleId=%d msgId=%d gc=%s gs=%s",
                battleId, messageId, gcHandler.getClass().getName(), gsHandler.getClass().getName()));
        }
        return gcHandler != null ? gcHandler : gsHandler;
    }

    private boolean isGuideBattle() {
        return battleType == BattleInfo.BattleType.GUIDE1 || battleType == BattleInfo.BattleType.GUIDE2;
    }
}
