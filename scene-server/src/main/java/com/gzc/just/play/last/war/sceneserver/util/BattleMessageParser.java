package com.gzc.just.play.last.war.sceneserver.util;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;

/**
 * 入站消息解析契约（进程级入口）：按 msgId 表驱动提取 userId / battleId。
 *
 * <p>原实现用两个 switch 只登记了 CreateBattle 与 3 个 GC 消息，其余一律
 * {@code LOGGER.error + null}，且 GC 分支是「读载荷前 8 字节」的占位实现。本类改为表驱动：
 * CreateBattle 走真实 protobuf 解析；22 个战斗内 GC 消息统一登记为「载荷不含 userId，
 * 由 Netty ctx 或路由层提供」，battleId 按 userId 反查；未登记消息只记 debug 不刷 error。
 * 全部已登记 msgId 均可解析，新增消息只需增加一个绑定（OCP）。
 */
@Component
public class BattleMessageParser {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleMessageParser.class);

    private static final int CREATE_BATTLE = CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE;

    /** 战斗内 GC 消息：与 battle 路由表的 22 个 msgId 一一对应。 */
    private static final int[] GC_BATTLE_MSG_IDS = {
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSellGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE,
        GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAutoAttack_VALUE,
    };

    /** 载荷不含 userId 时的统一解析器：返回 null 表示由 ctx / 路由层提供，属预期结果而非错误。 */
    private static final Function<byte[], Long> NO_PAYLOAD_USER_ID = data -> null;

    private final Map<Integer, Function<byte[], Long>> userIdResolvers = new HashMap<>();

    private final Map<Integer, BiFunction<byte[], Long, Long>> battleIdResolvers = new HashMap<>();

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Autowired
    public BattleMessageParser(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        userIdResolvers.put(CREATE_BATTLE, this::extractUserIdFromCreateBattle);
        battleIdResolvers.put(CREATE_BATTLE, (data, userId) -> extractBattleIdFromCreateBattle(data));
        for (int msgId : GC_BATTLE_MSG_IDS) {
            userIdResolvers.put(msgId, NO_PAYLOAD_USER_ID);
            battleIdResolvers.put(msgId, (data, userId) -> resolveBattleIdByUser(userId));
        }
    }

    /**
     * 从消息中提取用户 ID：优先取 Netty ctx 的 playerId，再按 msgId 查解析表。
     *
     * @param messageId   消息 ID
     * @param messageData 消息数据
     * @param ctx         Netty 通道上下文
     * @return 用户 ID；载荷不含或无法解析时返回 null
     */
    public Long extractUserIdFromMessage(int messageId, byte[] messageData, ChannelHandlerContext ctx) {
        if (ctx != null) {
            AttributeKey<Long> playerIdKey = AttributeKey.valueOf("playerId");
            Long playerId = ctx.channel().attr(playerIdKey).get();
            if (playerId != null) {
                return playerId;
            }
        }
        Function<byte[], Long> resolver = userIdResolvers.get(messageId);
        if (resolver == null) {
            LOGGER.debug("No userId resolver registered for msgId={}", messageId);
            return null;
        }
        return resolver.apply(messageData);
    }

    /**
     * 从消息中提取战斗 ID：按 msgId 查解析表。
     *
     * @param messageId   消息 ID
     * @param messageData 消息数据
     * @param userId      已知用户 ID，可为 null
     * @return 战斗 ID；无法解析时返回 null
     */
    public Long extractBattleIdFromMessage(int messageId, byte[] messageData, Long userId) {
        BiFunction<byte[], Long, Long> resolver = battleIdResolvers.get(messageId);
        if (resolver == null) {
            LOGGER.debug("No battleId resolver registered for msgId={}", messageId);
            return null;
        }
        return resolver.apply(messageData, userId);
    }

    private Long extractUserIdFromCreateBattle(byte[] messageData) {
        try {
            CSToSS.CreateBattle msg = CSToSS.CreateBattle.parseFrom(messageData);
            for (CSToSS.CreateBattle.CreateBattleUserInfo userInfo : msg.getUserinfoList()) {
                if (userInfo.hasIfAiRobot() && userInfo.getIfAiRobot()) {
                    continue;
                }
                if (userInfo.hasGuid()) {
                    return userInfo.getGuid();
                }
            }
            if (!msg.getUserinfoList().isEmpty() && msg.getUserinfoList().get(0).hasGuid()) {
                return msg.getUserinfoList().get(0).getGuid();
            }
        } catch (Exception e) {
            LOGGER.error("Failed to extract user ID from CREATE_BATTLE message", e);
        }
        return null;
    }

    private Long extractBattleIdFromCreateBattle(byte[] messageData) {
        try {
            CSToSS.CreateBattle msg = CSToSS.CreateBattle.parseFrom(messageData);
            if (msg.hasBattleid()) {
                return msg.getBattleid();
            }
        } catch (Exception e) {
            LOGGER.error("Failed to extract battle ID from CREATE_BATTLE message", e);
        }
        return null;
    }

    private Long resolveBattleIdByUser(Long userId) {
        if (userId == null || enhancedBattleSessionManager == null) {
            return null;
        }
        var battleInfo = enhancedBattleSessionManager.getUserBattleInfo(userId);
        return battleInfo != null ? battleInfo.getBattleId() : null;
    }
}
