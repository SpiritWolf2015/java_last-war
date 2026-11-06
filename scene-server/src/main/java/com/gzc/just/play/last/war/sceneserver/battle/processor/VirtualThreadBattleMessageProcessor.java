package com.gzc.just.play.last.war.sceneserver.battle.processor;

import java.nio.charset.StandardCharsets;
import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleMessageProcessor;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;

/**
 * 将战斗消息路由到战斗虚拟线程内处理。
 */
@BattleScope
public class VirtualThreadBattleMessageProcessor implements BattleMessageProcessor, InBattleController {

    private static final Logger LOGGER = LoggerFactory.getLogger(VirtualThreadBattleMessageProcessor.class);

    private final VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler;

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    private final com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager;

    @Inject
    public VirtualThreadBattleMessageProcessor(
        VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler,
        com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager enhancedBattleSessionManager,
        com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager) {
        this.virtualThreadBattleMessageHandler = virtualThreadBattleMessageHandler;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.gateServerManager = gateServerManager;
    }

    @Override
    public void process(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) throws Exception {
        switch (messageId) {
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE ->
                handleAskEnterBattle(playerId, messageBytes, ctx);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE -> handleAskMoveDir(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE ->
                virtualThreadBattleMessageHandler.handleStopMove(playerId);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE -> handleBuyGoods(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE -> handleUseGoods(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSellGoods_VALUE -> handleSellGoods(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveGoods_VALUE -> handleMoveGoods(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE -> handleBuyRebornHero(playerId, messageBytes);

            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE ->
                handleTrySelectHero(playerId, messageBytes, ctx);

            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE -> handleSelectHero(playerId, messageBytes, ctx);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE ->
                handleSelectRunePage(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE ->
                handleLoadComplete(playerId, messageBytes, ctx);

            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE -> handleAbsorbMonster(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE -> handleMovePos(playerId, messageBytes);

            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE -> handleLockTarget(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE -> handleUseSkill(playerId, messageBytes);
            // 对齐 C++ AskQuickBattleEnd（SSBattleMgr_GCMsg.cpp:285-295）：胜方 = 发起者英雄阵营
            case GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd_VALUE ->
                virtualThreadBattleMessageHandler.handleQuickBattleEnd(playerId);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE -> handleGuideStepComp(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE -> handleGasExplosion(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE ->
                handleReportAltarStrawSolder(playerId, messageBytes);

            // 对齐 C++ AskAttack（SSBattle_AskHandler.cpp:119）：skillId=0 表示“普攻”，
            // 由 handleNormalAttackInBattle 承接（不走固定技能 ID，普攻技能按单位配置表解析）。
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE ->
                virtualThreadBattleMessageHandler.handlePlayerAttack(playerId, 0L, 0);

            // 对齐 C++ AskStartAutoAttack（SSBattleMgr_GCMsg.cpp:266-269 -> SSAI_Hero.cpp:135-166）：
            // skillId=0 表示“普攻”，由 handleNormalAttackInBattle 承接
            // （锁定目标 -> 自动索敌 -> 置 m_ifAutoAttack -> 立即 AttackHeartBeat）。
            // 普攻技能 ID 不是全局常量 1001（配置表里不存在该技能），而是按单位配置表解析。
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAutoAttack_VALUE ->
                virtualThreadBattleMessageHandler.handlePlayerAttack(playerId, 0L, 0);

            default -> LOGGER.debug("Battle thread got unhandled msgId {} from player {}", messageId, playerId);
        }
    }

    private void handleAskEnterBattle(long playerId, byte[] bytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.AskEnterBattle msg = GCToSS.AskEnterBattle.parseFrom(bytes);
            var result = virtualThreadBattleMessageHandler.handleAskEnterBattle(
                playerId,
                msg.getBattleid(),
                "Player_" + playerId,
                playerId,
                msg.hasClientTime() ? msg.getClientTime() : null);

            if (!result.isSuccess()) {
                sendAskRet(playerId, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, result.getErrorCode());
                return;
            }

            if (result.isReconnect()) {
                sendReconnectInfo(playerId, result.getReconnectInfo());
            }
            sendHeroList(playerId, result.getHeroList());
            sendBattleStateChange(playerId, result.getBattleStateChange());

        } catch (Exception e) {
            LOGGER.error("handleAskEnterBattle failed", e);
        }
    }

    private void handleAskMoveDir(long playerId, byte[] bytes) {
        try {
            GCToSS.MoveDir msg = GCToSS.MoveDir.parseFrom(bytes);
            if (!msg.hasDir()) {
                return;
            }
            double x = msg.getDir().getX();
            double z = msg.getDir().getZ();
            var result = virtualThreadBattleMessageHandler.handlePlayerMove(playerId, x, z);
            if (!result.isSuccess()) {
                LOGGER.warn("AskMoveDir failed userId {} err {}", playerId, result.getErrorCode());
            }
        } catch (Exception e) {
            LOGGER.error("handleAskMoveDir failed", e);
        }
    }

    private void handleTrySelectHero(long playerId, byte[] bytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.TrySeleceHero msg = GCToSS.TrySeleceHero.parseFrom(bytes);
            LOGGER.info("[BATTLE_FLOW] BattleThread got TrySelectHero: userId={}, heroId={}", playerId,
                msg.getHeroid());
            virtualThreadBattleMessageHandler.handleTrySelectHero(playerId, msg.getHeroid());
        } catch (Exception e) {
            LOGGER.error("handleTrySelectHero failed", e);
        }
    }

    private void handleSelectHero(long playerId, byte[] bytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.SelectHero msg = GCToSS.SelectHero.parseFrom(bytes);
            int heroId = msg.getHeroid();
            virtualThreadBattleMessageHandler.handleSelectHero(playerId, heroId);
        } catch (Exception e) {
            LOGGER.error("handleSelectHero failed", e);
        }
    }

    private void handleSelectRunePage(long playerId, byte[] bytes) {
        try {
            GCToSS.SelectRunePage msg = GCToSS.SelectRunePage.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleSelectRunePage(playerId, msg.getPageindex());
        } catch (Exception e) {
            LOGGER.error("handleSelectRunePage failed", e);
        }
    }

    private void handleBuyGoods(long playerId, byte[] bytes) {
        try {
            GCToSS.BuyGoods msg = GCToSS.BuyGoods.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleBuyGoods(playerId, msg.getTypeid());
        } catch (Exception e) {
            LOGGER.error("handleBuyGoods failed", e);
        }
    }

    private void handleUseGoods(long playerId, byte[] bytes) {
        try {
            GCToSS.UseGoods msg = GCToSS.UseGoods.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleUseGoods(playerId, msg.getGoodspos());
        } catch (Exception e) {
            LOGGER.error("handleUseGoods failed", e);
        }
    }

    private void handleSellGoods(long playerId, byte[] bytes) {
        try {
            GCToSS.SellGoods msg = GCToSS.SellGoods.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleSellGoods(playerId, msg.getGoodspos());
        } catch (Exception e) {
            LOGGER.error("handleSellGoods failed", e);
        }
    }

    private void handleMoveGoods(long playerId, byte[] bytes) {
        try {
            GCToSS.MoveGoods msg = GCToSS.MoveGoods.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleMoveGoods(playerId, msg.getFrompos(), msg.getTopos());
        } catch (Exception e) {
            LOGGER.error("handleMoveGoods failed", e);
        }
    }

    private void handleBuyRebornHero(long playerId, byte[] bytes) {

        try {
            GCToSS.BuReborn.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleBuyRebornHero(playerId);
        } catch (Exception e) {
            LOGGER.error("handleBuyRebornHero failed", e);
        }
    }

    private void handleLoadComplete(long playerId, byte[] bytes, ChannelHandlerContext ctx) {

        try {
            GCToSS.LoadComplete.parseFrom(bytes); // 仅校验
            virtualThreadBattleMessageHandler.handleLoadBattleComplete(playerId);
        } catch (Exception e) {
            LOGGER.error("handleLoadComplete failed", e);
        }
    }

    private void handleMovePos(long playerId, byte[] bytes) {
        try {
            GCToSS.MoveTar msg = GCToSS.MoveTar.parseFrom(bytes);
            if (msg.hasPos()) {
                double x = msg.getPos().getX();
                double z = msg.getPos().getZ();
                virtualThreadBattleMessageHandler.handleMoveToPosition(playerId, x, z);
            }
        } catch (Exception e) {
            LOGGER.error("handleMovePos failed", e);
        }
    }

    private void handleAbsorbMonster(long playerId, byte[] bytes) {
        try {
            GCToSS.Absorb msg = GCToSS.Absorb.parseFrom(bytes);
            int removeSlot = msg.hasRemoveid() ? msg.getRemoveid() : 0;
            virtualThreadBattleMessageHandler.handleAbsorbMonster(playerId, removeSlot);
        } catch (Exception e) {
            LOGGER.error("handleAbsorbMonster failed", e);
        }
    }

    private void handleLockTarget(long playerId, byte[] bytes) {
        try {
            GCToSS.LockTar msg = GCToSS.LockTar.parseFrom(bytes);
            long guid = msg.hasGuid() ? msg.getGuid() : 0L;
            virtualThreadBattleMessageHandler.handleLockTarget(playerId, guid);
        } catch (Exception e) {
            LOGGER.error("handleLockTarget failed", e);
        }
    }

    private void handleUseSkill(long playerId, byte[] bytes) {
        try {
            GCToSS.UseSkill msg = GCToSS.UseSkill.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handlePlayerAttack(playerId, 0L, msg.getSkillid());
        } catch (Exception e) {
            LOGGER.error("handleUseSkill failed", e);
        }
    }

    private void handleReportAltarStrawSolder(long playerId, byte[] bytes) {
        try {
            GCToSS.ReportAltarStrawSolder msg = GCToSS.ReportAltarStrawSolder.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleReportAltarStrawSolder(playerId, msg);
        } catch (Exception e) {
            LOGGER.error("handleReportAltarStrawSolder failed", e);
        }
    }

    private void handleGasExplosion(long playerId, byte[] bytes) {
        try {
            GCToSS.GasExplosion.parseFrom(bytes); // 仅校验
            virtualThreadBattleMessageHandler.handleGasExplosion(playerId);
        } catch (Exception e) {
            LOGGER.error("handleGasExplosion failed", e);
        }
    }

    private void handleGuideStepComp(long playerId, byte[] bytes) {

        try {
            GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handleGuideStepComp(playerId, msg);
        } catch (Exception e) {
            LOGGER.error("handleGuideStepComp failed", e);
        }
    }

    private void broadcastHeroFreeStateSnapshot(long playerGuid, double x, double z) {

        try {
            var battle = enhancedBattleSessionManager.getUserBattleInfo(playerGuid);
            if (battle == null || battle.getBattleId() <= 0) {
                return;
            }

            var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
            if (session == null) {
                return;
            }

            Long heroObjGuid = session.getPlayerHeroObjGuid(playerGuid);
            if (heroObjGuid == null) {
                return;
            }

            int ix = (int) Math.round(x);
            int iz = (int) Math.round(z);

            var rt = session.getHeroRuntime(heroObjGuid);
            int angle = (rt != null) ? rt.getAngle() : 0;

            session.updateHeroPos(heroObjGuid, ix, iz, angle);

            var free = GSToGC.FreeState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
                .setObjguid(heroObjGuid)
                .setPos(GSToGC.Pos.newBuilder().setX(ix).setZ(iz).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

            enhancedBattleSessionManager.broadcastToBattle(
                battle.getBattleId(),
                free,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE);

        } catch (Exception e) {
            LOGGER.error("broadcastHeroFreeStateSnapshot failed", e);
        }
    }

    // ===== 回包工具（严格按 guid -> (gsid,gcnid) + gsid->channel 路由，不依赖入站 ctx） =====

    private boolean sendToUser(long guid, int otherMsgId, byte[] payload) {
        if (payload == null) {
            payload = new byte[0];
        }

        var netInfo = enhancedBattleSessionManager.getUserNetInfo(guid);
        if (netInfo == null || !netInfo.isValid()) {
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

    private void sendReconnectInfo(long guid, GSToGC.NotifyReconnectInfo reconnectInfo) {
        if (reconnectInfo == null) {
            return;
        }
        sendToUser(guid, GSToGC.MsgID.eMsgToGCFromCS_NotifyReconnectInfo_VALUE, reconnectInfo.toByteArray());
    }

    private void sendHeroList(long guid, GSToGC.HeroList heroList) {
        if (heroList == null) {
            return;
        }
        sendToUser(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList_VALUE, heroList.toByteArray());
    }

    private void sendBattleStateChange(long guid, GSToGC.BattleStateChange stateChange) {
        if (stateChange == null) {
            return;
        }
        sendToUser(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE, stateChange.toByteArray());
    }

    private void sendAskRet(long guid, int askId, int errorCode) {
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
