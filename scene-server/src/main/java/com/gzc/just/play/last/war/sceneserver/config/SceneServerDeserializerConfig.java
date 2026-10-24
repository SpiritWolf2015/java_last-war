package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.springframework.stereotype.Component;


/**
 * Scene Server 统一反序列化配置（仿 RobotClientDeserializerConfig 风格）
 */
@Component
    // AskPingSS, AskEnterBattle, TrySelectHero, SelectHero are forwarded by GateServer via ReportGCMsg.
    // They are deserialized manually in ReportGCMsgHandler or handled by GateServer forwarder.
    // To avoid "Overriding deserializer" warnings when running AllInOne, we comment them out here
    // as they are registered in GateServerDeserializerConfig.

    /*
    @MessageDeserializer(
        messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE, // 16385 GC->SS Ping
        messageType = GCToSS.AskPingSS.class,
        module = "scene-server",
        name = "AskPingSSDeserializer"
    )
    @MessageDeserializer(
        messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, // 16386
        messageType = GCToSS.AskEnterBattle.class,
        module = "scene-server",
        name = "AskEnterBattleDeserializer"
    )
    @MessageDeserializer(
        messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE, // 16505
        messageType = GCToSS.TrySeleceHero.class,
        module = "scene-server",
        name = "AskTrySelectHeroDeserializer"
    )
    @MessageDeserializer(
        messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE, // 16506
        messageType = GCToSS.SelectHero.class,
        module = "scene-server",
        name = "AskSelectHeroDeserializer"
    )
    */
    @MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.MsgID.eMsgToSSFromGS_AskRegiste_VALUE, // 16386
    messageType = com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.AskRegiste.class,
    module = "scene-server",
    name = "AskRegisteDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg_VALUE, // 16387
    messageType = com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.ReportGCMsg.class,
    module = "scene-server",
    name = "ReportGCMsgDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE, // 16500
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.CreateBattle.class,
    module = "scene-server",
    name = "CreateBattleDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_OneUserOnline_VALUE, // 16501
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyUserOnline.class,
    module = "scene-server",
    name = "OneUserOnlineDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_OneUserOffline_VALUE, // 16502
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyUserOffline.class,
    module = "scene-server",
    name = "OneUserOfflineDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_FinishBattleResponse_VALUE, // 16510
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.FinishBattleResponse.class,
    module = "scene-server",
    name = "FinishBattleResponseDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyUsetNetInfoChange_VALUE, // 16390
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyUsetNetInfoChange.class,
    module = "scene-server",
    name = "UserNetInfoChangeDeserializer"
)

@MessageDeserializer(
    // CS -> SS：商店配置（SSCfgMgr::AddShopCfg）
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyShopCfgList_VALUE, // 16395
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyShopCfgList.class,
    module = "scene-server",
    name = "NotifyShopCfgListDeserializer"
)
@MessageDeserializer(
    // CS -> SS：功能开关（结构化消息，不走 struct memcpy）
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySSGameSwitch_VALUE, // 16426
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.SSGameFuncSwitch.class,
    module = "scene-server",
    name = "NotifySSGameSwitchDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList_VALUE, // 16393
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyNPCCfgList.class,
    module = "scene-server",
    name = "NotifyNPCCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList_VALUE, // 16394
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyHeroCfgList.class,
    module = "scene-server",
    name = "NotifyHeroCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyGoodsCfgList_VALUE, // 16396
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyGoodsCfgList.class,
    module = "scene-server",
    name = "NotifyGoodsCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyNewSkillCfgList_VALUE, // 16404
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyNewSkillCfgList.class,
    module = "scene-server",
    name = "NotifyNewSkillCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList_VALUE, // 16405
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelAccountCfgCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelAccountCfgCfgListDeserializer"
)



@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelEmitCfgList_VALUE, // 16406
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelEmitCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelEmitCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelRangeCfgList_VALUE, // 16407
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelRangeCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelRangeCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLeadingCfgList_VALUE, // 16408
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelLeadingCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelLeadingCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelBufCfgList_VALUE, // 16409
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelBufCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelBufCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSummonCfgList_VALUE, // 16410
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelSummonCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelSummonCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelMoveCfgList_VALUE, // 16411
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelMoveCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelMoveCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelSwitchCfgList_VALUE, // 16412
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelSwitchCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelSwitchCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelPurificationCfgList_VALUE, // 16418
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelPurificationCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelPurificationCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLinkCfgList_VALUE, // 16420
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifySkillModelLinkCfgList.class,
    module = "scene-server",
    name = "NotifySkillModelLinkCfgListDeserializer"
)

@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveSkillCfgList_VALUE, // 16413
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyPassitiveSkillCfgList.class,
    module = "scene-server",
    name = "NotifyPassitiveSkillCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList_VALUE, // 16414
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyPassitiveEffectBloodSeekCfgList.class,
    module = "scene-server",
    name = "NotifyPassitiveEffectBloodSeekCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList_VALUE, // 16415
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyPassitiveEffectReboundCfgList.class,
    module = "scene-server",
    name = "NotifyPassitiveEffectReboundCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReliveCfgList_VALUE, // 16416
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyPassitiveEffectReliveCfgList.class,
    module = "scene-server",
    name = "NotifyPassitiveEffectReliveCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAICfgList_VALUE, // 16417
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyRobotAICfgList.class,
    module = "scene-server",
    name = "NotifyRobotAICfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAIPathCfgList_VALUE, // 16419
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyRobotAIPathCfgList.class,
    module = "scene-server",
    name = "NotifyRobotAIPathCfgListDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_NotifyOBUser_VALUE, // 16429
    messageType = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.NotifyOBUser.class,
    module = "scene-server",
    name = "NotifyOBUserDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.MsgID.eMsgToSSFromGS_UserOffLine_VALUE, // 16388
    messageType = com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.UserOffLine.class,
    module = "scene-server",
    name = "GSUserOfflineDeserializer"
)
public class SceneServerDeserializerConfig {
}




