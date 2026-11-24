package com.gzc.just.play.last.war.sceneserver.handler;

import java.nio.charset.StandardCharsets;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;

/**
 * 处理 Gate 转发来的客户端战斗消息
 */
@MessageHandler(name = "SceneReportGCMsgHandler", serverTypes = ServerType.SCENE_SERVER,
    peer = MessagePeer.GS)
public class ReportGCMsgHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReportGCMsgHandler.class);

    private static final int MSG_ID_ASK_ENTER_BATTLE = 16386;

    private static final int MSG_ID_ASK_MOVE_DIR = 16387;

    private static final int MSG_ID_ASK_TRY_SELECT_HERO = 16505;

    private static final int MSG_ID_ASK_SELECT_HERO = 16506;

    private static final int MSG_ID_ASK_SELECT_RUNE_PAGE = 16507;

    private static final int MSG_ID_LOAD_COMPLETE = 16520;

    private static final int MSG_ID_ASK_MOVE_POS = 16409;

    private static final int MSG_ID_ASK_BUY_REBORN = 16401;

    private static final int MSG_ID_ASK_LOCK_TARGET = 16396;

    private static final int MSG_ID_ASK_USE_SKILL = 16395;

    private static final int MSG_ID_ASK_ATTACK = 16394;

    private static final int MSG_ID_ASK_AUTO_ATTACK = 16406;

    private static final int MSG_ID_ASK_STOP_MOVE = 16388;

    private static final int MSG_ID_ASK_BUY_GOODS = 16389;

    private static final int MSG_ID_ASK_USE_GOODS = 16390;

    private static final int MSG_ID_ASK_SELL_GOODS = 16391;

    private static final int MSG_ID_ASK_MOVE_GOODS = 16392;

    private static final int MSG_ID_REPORT_ALTAR_STRAW_SOLDER = 16397;

    private static final int MSG_ID_ASK_ABSORB_MONSTER = 16398;

    private static final int MSG_ID_ASK_GAS_EXPLOSION = 16400;

    private static final int MSG_ID_ASK_GUIDE_STEP_COMP = 16540;

    /** GM / 客户端快速结束（对齐 C++ OnMsgFromGC_AskQuickBattleEnd，SSBattleMgr_GCMsg.cpp:285-295） */
    private static final int MSG_ID_ASK_QUICK_BATTLE_END = 16412;

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public ReportGCMsgHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public ReportGCMsgHandler(
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.gateServerManager = gateServerManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToSS.ReportGCMsg reportMsg = null;
        if (message instanceof byte[]) {
            reportMsg = GSToSS.ReportGCMsg.parseFrom((byte[]) message);
        } else if (message instanceof GSToSS.ReportGCMsg) {
            reportMsg = (GSToSS.ReportGCMsg) message;
        }

        if (reportMsg == null) {
            LOGGER.error("Failed to parse ReportGCMsg");
            return;
        }

        int nsid = reportMsg.getNsid();
        int otherMsgId = reportMsg.getOthermsgid();
        String otherMsgStr = reportMsg.getOthermsg();
        // proto 中 othermsg 是 string，使用 ISO_8859_1 保持字节不变
        byte[] otherMsgBytes = otherMsgStr != null ? otherMsgStr.getBytes(StandardCharsets.ISO_8859_1) : new byte[0];

        if (otherMsgId == MSG_ID_ASK_ENTER_BATTLE || otherMsgId == MSG_ID_ASK_TRY_SELECT_HERO
            || otherMsgId == MSG_ID_ASK_SELECT_HERO) {
            LOGGER.info("[BATTLE_FLOW] ReportGCMsg received: nsid={}, otherMsgId={}, payloadLen={}", nsid, otherMsgId,
                otherMsgBytes.length);
        } else if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Received forwarded battle message {} from Gate for nsid {} (payloadLen={})", otherMsgId, nsid,
                otherMsgBytes.length);
        }

        switch (otherMsgId) {
            case MSG_ID_ASK_ENTER_BATTLE:
                handleAskEnterBattle(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_TRY_SELECT_HERO:
                handleTrySelectHero(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_SELECT_HERO:
                handleSelectHero(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_SELECT_RUNE_PAGE:
                handleSelectRunePage(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_LOAD_COMPLETE:
                handleLoadComplete(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_MOVE_DIR:
                handleMoveDir(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_MOVE_POS:
                handleMovePos(nsid, otherMsgBytes, ctx);
                break;

            case MSG_ID_ASK_LOCK_TARGET:
                handleLockTarget(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_USE_SKILL:
                handleUseSkill(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_QUICK_BATTLE_END:
                handleQuickBattleEnd(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_ATTACK:
                handleAttack(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_AUTO_ATTACK:
                handleAutoAttack(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_STOP_MOVE:
                handleStopMove(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_BUY_GOODS:
                handleBuyGoods(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_USE_GOODS:
                handleUseGoods(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_SELL_GOODS:
                handleSellGoods(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_MOVE_GOODS:
                handleMoveGoods(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_BUY_REBORN:

                handleBuyRebornHero(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_REPORT_ALTAR_STRAW_SOLDER:

                handleReportAltarStrawSolder(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_ABSORB_MONSTER:
                handleAbsorbMonster(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_GAS_EXPLOSION:
                handleGasExplosion(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_GUIDE_STEP_COMP:
                handleGuideStepComp(nsid, otherMsgBytes, ctx);
                break;

            default:
                LOGGER.debug("Received forwarded battle message {} from Gate for nsid {}", otherMsgId, nsid);
                break;

        }
    }

    private void handleAskEnterBattle(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.AskEnterBattle msg = GCToSS.AskEnterBattle.parseFrom(msgBytes);
            long battleId = msg.getBattleid();

            Integer gsid = resolveGsidFromGateChannel(ctx);
            Long guid = (gsid != null) ? enhancedBattleSessionManager.resolveGuidByNetInfo(gsid, nsid) : null;
            if (guid == null) {
                LOGGER.warn("[BATTLE_FLOW] EnterBattle ignored: cannot resolve guid by netinfo: gsid={}, nsid={}", gsid,
                    nsid);
                sendAskRet(ctx, nsid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, 2);
                return;
            }

            LOGGER.info("Player guid {} (gsid={}, nsid={}) requesting enter battle {}", guid, gsid, nsid, battleId);
            boolean accepted = enhancedBattleSessionManager.submitBattleMessage(
                battleId,
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
                msg.toByteArray(),
                ctx);

            if (!accepted) {
                // 这里失败通常意味着 battle session 尚未建立或路由条件不满足
                LOGGER.warn("[BATTLE_FLOW] EnterBattle submit failed: nsid={}, battleId={}, battlesTotal={}",
                    nsid, battleId, enhancedBattleSessionManager.getTotalBattleCount());
                sendAskRet(ctx, nsid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, 2);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle AskEnterBattle", e);
        }
    }

    private void handleTrySelectHero(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.TrySeleceHero.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("[BATTLE_FLOW] TrySelectHero ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                var battle = enhancedBattleSessionManager.getUserBattleInfo(guid);
                LOGGER.warn(
                    "[BATTLE_FLOW] TrySelectHero submit failed: guid={}, nsid={}, battleKnown={}, battlesTotal={}",
                    guid,
                    nsid,
                    battle != null ? battle.getBattleId() : null,
                    enhancedBattleSessionManager.getTotalBattleCount());
            } else {
                LOGGER.info("[BATTLE_FLOW] TrySelectHero submitted: guid={}, nsid={}, payloadLen={}", guid, nsid,
                    msgBytes != null ? msgBytes.length : -1);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle TrySelectHero", e);
        }
    }

    private void handleSelectHero(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.SelectHero.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("[BATTLE_FLOW] SelectHero ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                var battle = enhancedBattleSessionManager.getUserBattleInfo(guid);
                LOGGER.warn("[BATTLE_FLOW] SelectHero submit failed: guid={}, nsid={}, battleKnown={}, battlesTotal={}",
                    guid,
                    nsid,
                    battle != null ? battle.getBattleId() : null,
                    enhancedBattleSessionManager.getTotalBattleCount());
            } else if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_FLOW] SelectHero submitted: guid={}, nsid={}", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle SelectHero", e);
        }
    }

    private void handleSelectRunePage(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.SelectRunePage.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("SelectRunePage ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("SelectRunePage submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle SelectRunePage", e);
        }
    }

    private void handleLoadComplete(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {

        try {
            LOGGER.info("Player nsid {} reported load complete", nsid);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("LoadComplete ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("LoadComplete submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle LoadComplete", e);
        }
    }

    private void handleMoveDir(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.MoveDir.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("MoveDir ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("MoveDir submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle MoveDir", e);
        }
    }

    private void handleMovePos(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {

        try {
            GCToSS.MoveTar.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("MovePos ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("MovePos submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {

            LOGGER.error("Failed to handle MovePos", e);
        }
    }

    /**
     * GM / 客户端快速结束：把 16412 转发进战斗线程（对齐 C++ OnMsgFromGC_AskQuickBattleEnd）。
     */
    private void handleQuickBattleEnd(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.AskQuickBattleEnd.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("QuickBattleEnd ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("QuickBattleEnd submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle QuickBattleEnd", e);
        }
    }

    private void handleLockTarget(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.LockTar.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("LockTarget ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("LockTarget submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle LockTarget", e);
        }
    }

    private void handleUseSkill(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {

        try {
            GCToSS.UseSkill.parseFrom(msgBytes); // 验证
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("UseSkill ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("UseSkill submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle UseSkill", e);
        }
    }

    private void handleAttack(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("Attack ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("Attack submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle Attack", e);
        }
    }

    /**
     * eMsgToGSToSSFromGC_AskAutoAttack(16406)：对齐 C++ AskStartAutoAttack，客户端点击/持续普攻的入口。
     * GCToSS.AutoAtk 无业务字段（只有 msgnum），无需解析消息体。
     */
    private void handleAutoAttack(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("AutoAttack ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAutoAttack_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("AutoAttack submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle AutoAttack", e);
        }
    }

    private void handleStopMove(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("StopMove ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("StopMove submit failed for guid={} (nsid={})", guid, nsid);
            }

        } catch (Exception e) {
            LOGGER.error("Failed to handle StopMove", e);
        }
    }

    private void handleBuyGoods(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.BuyGoods.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("BuyGoods ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("BuyGoods submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle BuyGoods", e);
        }
    }

    private void handleUseGoods(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.UseGoods.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("UseGoods ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("UseGoods submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle UseGoods", e);
        }
    }

    private void handleSellGoods(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.SellGoods.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("SellGoods ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSellGoods_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("SellGoods submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle SellGoods", e);
        }
    }

    private void handleMoveGoods(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.MoveGoods.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("MoveGoods ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveGoods_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("MoveGoods submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle MoveGoods", e);
        }
    }

    private void handleAbsorbMonster(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {

        try {
            GCToSS.Absorb.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("AbsorbMonster ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("AbsorbMonster submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle AbsorbMonster", e);
        }
    }

    private void handleBuyRebornHero(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.BuReborn.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("BuyRebornHero ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("BuyRebornHero submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle BuyRebornHero", e);
        }
    }

    private void handleReportAltarStrawSolder(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {

        try {
            GCToSS.ReportAltarStrawSolder.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("ReportAltarStrawSolder ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("ReportAltarStrawSolder submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle ReportAltarStrawSolder", e);
        }
    }

    private void handleGasExplosion(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.GasExplosion.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("GasExplosion ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("GasExplosion submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle GasExplosion", e);
        }
    }

    private void handleGuideStepComp(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {

        try {
            GCToSS.AskSSGuideStepComp.parseFrom(msgBytes);
            Long guid = resolveGuidFromGateForward(nsid, ctx);
            if (guid == null) {
                LOGGER.warn("GuideStepComp ignored: cannot resolve guid for nsid={}", nsid);
                return;
            }

            boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE,
                msgBytes,
                ctx);
            if (!accepted) {
                LOGGER.warn("GuideStepComp submit failed for guid={} (nsid={})", guid, nsid);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to handle GuideStepComp", e);
        }
    }

    private Integer resolveGsidFromGateChannel(ChannelHandlerContext ctx) {
        if (ctx == null || ctx.channel() == null || gateServerManager == null) {
            return null;
        }
        try {
            var info = gateServerManager.getGateServerByChannel(ctx.channel());
            return info != null ? info.getServerId() : null;
        } catch (Exception e) {
            LOGGER.warn("resolveGsidFromGateChannel failed", e);
            return null;
        }
    }

    private Long resolveGuidFromGateForward(int nsid, ChannelHandlerContext ctx) {
        Integer gsid = resolveGsidFromGateChannel(ctx);
        return gsid != null ? enhancedBattleSessionManager.resolveGuidByNetInfo(gsid, nsid) : null;
    }

    /**
     * 发送战斗状态变更通知 (通过 GSToGC)
     */
    private void sendHeroList(ChannelHandlerContext ctx, int nsid, GSToGC.HeroList heroList) {
        if (heroList == null) {
            return;
        }
        try {
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(heroList.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            LOGGER.debug("Sent HeroList to nsid {}", nsid);
        } catch (Exception e) {
            LOGGER.error("Failed to send HeroList", e);
        }
    }

    private void sendBattleStateChange(ChannelHandlerContext ctx, int nsid, GSToGC.BattleStateChange stateChange) {
        if (stateChange == null) {
            return;
        }
        try {
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(stateChange.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            LOGGER.debug("Sent BattleStateChange {} to nsid {}", stateChange.getState(), nsid);
        } catch (Exception e) {
            LOGGER.error("Failed to send BattleStateChange", e);
        }
    }

    private void sendAskRet(ChannelHandlerContext ctx, int nsid, int askId, int errorCode) {
        try {
            GSToGC.AskRet askRet = GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(askId)
                .setErrorcode(errorCode)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(askRet.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            LOGGER.debug("Sent AskRet askId={} errorCode={} to nsid {}", askId, errorCode, nsid);
        } catch (Exception e) {
            LOGGER.error("Failed to send AskRet", e);
        }
    }

    /**
     * 发送尝试选择英雄响应
     */
    private void sendTryChooseHeroResponse(ChannelHandlerContext ctx, int nsid, int heroId) {
        try {
            GSToGC.TryToChooseHero response = GSToGC.TryToChooseHero.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero)
                .setPos(0)
                .setHeroid(heroId)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(response.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            LOGGER.debug("Sent TryChooseHero response to nsid {}", nsid);
        } catch (Exception e) {
            LOGGER.error("Failed to send TryChooseHero response", e);
        }
    }

    /**
     * 发送英雄信息
     */
    private void sendHeroInfo(ChannelHandlerContext ctx, int nsid, int heroId) {
        try {
            GSToGC.HeroPosInfo heroPosInfo = GSToGC.HeroPosInfo.newBuilder()
                .setPos(0)
                .setHeroid(heroId)
                .build();

            GSToGC.HeroInfo heroInfo = GSToGC.HeroInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo)
                .setHeroposinfo(heroPosInfo)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(heroInfo.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            LOGGER.debug("Sent HeroInfo to nsid {}", nsid);
        } catch (Exception e) {
            LOGGER.error("Failed to send HeroInfo", e);
        }
    }

    @Override
    public int getMessageId() {
        return 16387; // eMsgToSSFromGS_ReportGCMsg
    }

    @Override
    public String getName() {
        return "SceneReportGCMsgHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
