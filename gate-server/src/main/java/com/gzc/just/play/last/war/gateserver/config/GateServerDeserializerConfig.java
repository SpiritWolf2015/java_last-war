package com.gzc.just.play.last.war.gateserver.config;

import com.google.protobuf.Empty;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;

/**
 * Gate Server 消息反序列化器配置
 */
@MessageDeserializer(
    //登录消息
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE,
    messageType = GCToCS.Login.class,
    module = "gate-server",
    name = "GateLoginDeserializer")
@MessageDeserializer(
    //完善用户信息（GC->CS，注意：与 GSToCS.ReportGCMsg 同为 8195，但本侧按 GC 语义解析）
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskComleteUserInfo_VALUE,
    messageType = GCToCS.CompleteInfo.class,
    module = "gate-server",
    name = "CompleteInfoDeserializer")
@MessageDeserializer(
    // 链路：CS -> GS -> 客户端
    messageId = CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC_VALUE,
    messageType = CSToGS.OrderPostToGC.class,
    module = "gate-server",
    name = "OrderPostToGCDeserializer")
@MessageDeserializer(
    // 链路：SS -> GS -> 客户端
    messageId = com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.class,
    module = "gate-server",
    name = "OrderPostToGCFromSSDeserializer")
//-------------注册匹配相关消息：创建/加入/移除/开始/停止匹配队伍（MsgID 8280/8281/8282/8284/8285）start-------------------
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskCreateMatchTeam_VALUE,
    messageType = GCToCS.AskCreateMatchTeam.class,
    module = "gate-server",
    name = "AskCreateMatchTeamDeserializer")
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskAddMatchTeam_VALUE,
    messageType = GCToCS.AskAddMatchTeam.class,
    module = "gate-server",
    name = "AskAddMatchTeamDeserializer")
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskRemoveMatchTeam_VALUE,
    messageType = GCToCS.AskRemoveMatchTeam.class,
    module = "gate-server",
    name = "AskRemoveMatchTeamDeserializer")
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskInviteJoinMatchTeam_VALUE,
    messageType = GCToCS.AskInviteJoinMatchTeam.class,
    module = "gate-server",
    name = "AskInviteJoinMatchTeamDeserializer")
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskStartMatch_VALUE,
    messageType = GCToCS.AskStartMatch.class,
    module = "gate-server",
    name = "AskStartMatchDeserializer")
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskStopMatch_VALUE,
    messageType = GCToCS.AskStopMatch.class,
    module = "gate-server",
    name = "AskStopMatchDeserializer")
@MessageDeserializer(
    // 请求匹配队伍列表/上线推送（C++ CCSBattleMgr::OnMsgFromGC_QuestMatchTeamList）
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_RequestMatchTeamList_VALUE,
    messageType = GCToCS.RequestMatchTeamList.class,
    module = "gate-server",
    name = "RequestMatchTeamListDeserializer")
//-------------注册匹配相关消息：创建/加入/移除/开始/停止匹配队伍（MsgID 8280/8281/8282/8284/8285）end-------------------
// SceneServer 直连消息（GC->SS）
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskPingSS.class,
    module = "gate-server",
    name = "AskPingSSDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskEnterBattle.class,
    module = "gate-server",
    name = "AskEnterBattleDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MoveDir.class,
    module = "gate-server",
    name = "MoveDirDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.StopMove.class,
    module = "gate-server",
    name = "StopMoveDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.BuyGoods.class,
    module = "gate-server",
    name = "BuyGoodsDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.UseGoods.class,
    module = "gate-server",
    name = "UseGoodsDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSellGoods_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.SellGoods.class,
    module = "gate-server",
    name = "SellGoodsDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveGoods_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MoveGoods.class,
    module = "gate-server",
    name = "MoveGoodsDeserializer")
@MessageDeserializer(
    messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportBattleLoadingState_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.ReportBattleLoadingState.class,
    module = "gate-server",
    name = "ReportBattleLoadingStateDeserializer")
@MessageDeserializer(
    // 协议里仅定义了 MsgId，但未给出具体 message 结构：用 Empty 透传原始 payload（unknown fields 会被保留）
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE,
    messageType = Empty.class,
    module = "gate-server",
    name = "AskAttackEmptyDeserializer")
@MessageDeserializer(
    // 同上：AskCancelAbsorbSkill 未定义 message 结构
    messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskCancelAbsorbSkill_VALUE,
    messageType = Empty.class,
    module = "gate-server",
    name = "AskCancelAbsorbSkillEmptyDeserializer")
@MessageDeserializer(
    // 同上：AskOBBattle 未定义 message 结构
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskOBBattle_VALUE,
    messageType = Empty.class,
    module = "gate-server",
    name = "AskOBBattleEmptyDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.UseSkill.class,
    module = "gate-server",
    name = "UseSkillDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.LockTar.class,
    module = "gate-server",
    name = "LockTargetDeserializer")
@MessageDeserializer(
    messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.ReportAltarStrawSolder.class,
    module = "gate-server",
    name = "ReportAltarStrawSolderDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.Absorb.class,
    module = "gate-server",
    name = "AbsorbMonsterDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.GasExplosion.class,
    module = "gate-server",
    name = "GasExplosionDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.BuReborn.class,
    module = "gate-server",
    name = "BuyRebornHeroDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_GMCmd_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.GMCmd.class,
    module = "gate-server",
    name = "GMCmdDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_StepId_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.StepID.class,
    module = "gate-server",
    name = "StepIdDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBornNPC_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskBornNPC.class,
    module = "gate-server",
    name = "AskBornNPCDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAutoAttack_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AutoAtk.class,
    module = "gate-server",
    name = "AskAutoAttackDeserializer")
@MessageDeserializer(
    messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideEndJumpToHall_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.GuideJumpToHall.class,
    module = "gate-server",
    name = "AskGuideEndJumpToHallDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskReconnect_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskReconnect.class,
    module = "gate-server",
    name = "AskReconnectDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MoveTar.class,
    module = "gate-server",
    name = "AskMovePosDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAlwaysAutoAtk_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AlwaysAutoAtk.class,
    module = "gate-server",
    name = "AskAlwaysAutoAtkDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.TrySeleceHero.class,
    module = "gate-server",
    name = "AskTrySelectHeroDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.SelectHero.class,
    module = "gate-server",
    name = "AskSelectHeroDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.SelectRunePage.class,
    module = "gate-server",
    name = "AskSelectRunePageDeserializer")
@MessageDeserializer(
    messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.LoadComplete.class,
    module = "gate-server",
    name = "ReportLoadBattleCompleteDeserializer")
@MessageDeserializer(
    messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskHeroAttributesInfo_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskHeroAttributesInfo.class,
    module = "gate-server",
    name = "AskHeroAttributesInfoDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskHerosBattleInfo_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.HerosBattleInfo.class,
    module = "gate-server",
    name = "AskHerosBattleInfoDeserializer")
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskSSGuideStepComp.class,
    module = "gate-server",
    name = "AskGuideStepCompDeserializer")
@MessageDeserializer(
    // 引导战建战请求（GC->GS->CS）：8240 经 ReportGCMsg(8195) 包装转发到 CentralServer
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskGuideBattle_VALUE,
    messageType = GCToCS.AskCSCreateGuideBattle.class,
    module = "gate-server",
    name = "AskCSCreateGuideBattleDeserializer")
@MessageDeserializer(
    // 引导步骤完成（GC->GS->CS）：8242 经 ReportGCMsg(8195) 包装转发到 CentralServer
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_CompCSGuideStepId_VALUE,
    messageType = GCToCS.GuideCSStepComp.class,
    module = "gate-server",
    name = "GuideCSStepCompDeserializer")
@MessageDeserializer(
    // 改名（GC->GS->CS）：CS 侧 ReportGCMsgHandler 按 GCToCS.ChangeNickName 解析
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskChangeNickName_VALUE,
    messageType = GCToCS.ChangeNickName.class,
    module = "gate-server",
    name = "ChangeNickNameDeserializer")
@MessageDeserializer(
    // 改头像（GC->GS->CS）：CS 侧 ReportGCMsgHandler 按 GCToCS.AskChangeheaderId 解析
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskChangeheaderId_VALUE,
    messageType = GCToCS.AskChangeheaderId.class,
    module = "gate-server",
    name = "AskChangeheaderIdDeserializer")
public class GateServerDeserializerConfig implements DeserializerConfigSource {
}
