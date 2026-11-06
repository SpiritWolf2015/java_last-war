package com.gzc.just.play.last.war.sceneserver.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

@DisplayName("入站消息解析契约：表驱动替代 switch")
class BattleMessageParserTest {

    private static final int CREATE_BATTLE = CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE;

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

    private BattleMessageParser parser(EnhancedBattleSessionManager manager) {
        return new BattleMessageParser(manager);
    }

    @Test
    @DisplayName("CreateBattle 应真实解析 userId 与 battleId")
    void createBattleShouldResolveIds() {
        CSToSS.CreateBattle msg = CSToSS.CreateBattle.newBuilder()
            .setBattleid(778L)
            .addUserinfo(CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder().setGuid(9001L).build())
            .build();
        BattleMessageParser parser = parser(mock(EnhancedBattleSessionManager.class));

        assertEquals(Long.valueOf(9001L), parser.extractUserIdFromMessage(CREATE_BATTLE, msg.toByteArray(), null));
        assertEquals(Long.valueOf(778L), parser.extractBattleIdFromMessage(CREATE_BATTLE, msg.toByteArray(), null));
    }

    @Test
    @DisplayName("22 个战斗内 GC 消息全部登记：载荷不含 ID，返回 null 而非报错")
    void allGcBattleMsgIdsShouldBeRegistered() {
        BattleMessageParser parser = parser(mock(EnhancedBattleSessionManager.class));

        for (int msgId : GC_BATTLE_MSG_IDS) {
            assertNull(parser.extractUserIdFromMessage(msgId, new byte[0], null));
            assertNull(parser.extractBattleIdFromMessage(msgId, new byte[0], null));
        }
    }

    @Test
    @DisplayName("GC 消息的 battleId 应按 userId 从 manager 反查")
    void gcBattleIdShouldResolveViaManager() {
        EnhancedBattleSessionManager manager = mock(EnhancedBattleSessionManager.class);
        BattleInfo info = new BattleInfo();
        info.setBattleId(555L);
        when(manager.getUserBattleInfo(1L)).thenReturn(info);
        BattleMessageParser parser = parser(manager);

        assertEquals(Long.valueOf(555L), parser.extractBattleIdFromMessage(
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE, new byte[0], 1L));
    }

    @Test
    @DisplayName("未登记 msgId 返回 null 且不抛异常")
    void unknownMsgIdShouldReturnNull() {
        BattleMessageParser parser = parser(mock(EnhancedBattleSessionManager.class));

        assertNull(parser.extractUserIdFromMessage(999999, new byte[0], null));
        assertNull(parser.extractBattleIdFromMessage(999999, new byte[0], null));
    }
}
