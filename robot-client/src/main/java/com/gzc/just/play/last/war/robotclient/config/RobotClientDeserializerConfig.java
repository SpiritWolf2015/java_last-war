package com.gzc.just.play.last.war.robotclient.config;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.protobuf.bs.bstogc.BSToGC;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ls.lstogc.LSToGC;

/**
 * Robot Client 消息反序列化器配置
 *
 * 使用声明式注解方式配置所有消息的反序列化器。
 */
@Component
@MessageDeserializer(
    messageId = LSToGC.MsgID.eMsgToGCFromLS_NotifyLoginResult_VALUE,
    messageType = LSToGC.LoginResult.class,
    module = "robot-client",
    name = "LoginResultDeserializer")
@MessageDeserializer(
    messageId = LSToGC.MsgID.eMsgToGCFromLS_NotifyServerBSAddr_VALUE,
    messageType = LSToGC.ServerBSAddr.class,
    module = "robot-client",
    name = "ServerBSAddrDeserializer")
@MessageDeserializer(
    messageId = BSToGC.MsgID.eMsgToGCFromBS_OneClinetLoginCheckRet_VALUE,
    messageType = BSToGC.ClinetLoginCheckRet.class,
    module = "robot-client",
    name = "ClinetLoginCheckRetDeserializer")
@MessageDeserializer(
    messageId = BSToGC.MsgID.eMsgToGCFromBS_AskGateAddressRet_VALUE,
    messageType = BSToGC.AskGateAddressRet.class,
    module = "robot-client",
    name = "AskGateAddressRetDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyUserBaseInfo_VALUE,
    messageType = GSToGC.UserBaseInfo.class,
    module = "robot-client",
    name = "UserBaseInfoDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList_VALUE,
    messageType = GSToGC.HeroList.class,
    module = "robot-client",
    name = "NotifyHeroListDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE,
    messageType = GSToGC.AskRet.class,
    module = "robot-client",
    name = "AskRetDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE,
    messageType = GSToGC.PingRet.class,
    module = "robot-client",
    name = "HeartbeatResponseDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE,
    messageType = GSToGC.BattleBaseInfo.class,
    module = "robot-client",
    name = "BattleBaseInfoDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo_VALUE,
    messageType = GSToGC.BattleSeatPosInfo.class,
    module = "robot-client",
    name = "BattleSeatPosInfoDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE,
    messageType = GSToGC.BattleStateChange.class,
    module = "robot-client",
    name = "BattleStateChangeDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE,
    messageType = GSToGC.HeroInfo.class,
    module = "robot-client",
    name = "BattleHeroInfoDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE,
    messageType = GSToGC.TryToChooseHero.class,
    module = "robot-client",
    name = "TryToChooseHeroDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE,
    messageType = GSToGC.BattleFinish.class,
    module = "robot-client",
    name = "BattleFinishDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE,
    messageType = GSToGC.HPChange.class,
    module = "robot-client",
    name = "HPChangeDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE,
    messageType = GSToGC.MpChange.class,
    module = "robot-client",
    name = "MpChangeDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE,
    messageType = GSToGC.NotifyHPInfo.class,
    module = "robot-client",
    name = "NotifyHPInfoDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo_VALUE,
    messageType = GSToGC.NotifyMPInfo.class,
    module = "robot-client",
    name = "NotifyMPInfoDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE,
    messageType = GSToGC.NotifyHeroInfo.class,
    module = "robot-client",
    name = "NotifyHeroInfoDeserializer")
@MessageDeserializer(
    messageId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE,
    messageType = GSToGC.GOAppear.class,
    module = "robot-client",
    name = "GOAppearDeserializer")
public class RobotClientDeserializerConfig implements DeserializerConfigSource {
}
