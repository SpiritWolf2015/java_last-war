package com.gzc.just.play.last.war.centralserver.config;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * Central Server 消息反序列化配置
 */
@MessageDeserializer(
    // SS -> CS：请求全量配置（与 AskRegiste 同属 SceneServer 启动握手）
    messageId = com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS.MsgID.eMsgToCSFromSS_AskAllCfgList_VALUE, // 8199
    messageType = com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS.AskAllCfgList.class,
    module = "central-server",
    name = "SsAskAllCfgListDeserializer")
@MessageDeserializer(
    messageId = 8195, // eMsgToCSFromGS_ReportGCMsg
    messageType = GSToCS.ReportGCMsg.class,
    module = "central-server",
    name = "ReportGCMsgDeserializer")
@MessageDeserializer(
    messageId = 8194, // eMsgToCSFromGS_AskRegiste
    messageType = GSToCS.AskRegiste.class,
    module = "central-server",
    name = "AskRegisteDeserializer")
@MessageDeserializer(
    messageId = SSToCS.MsgID.eMsgToCSFromSS_CreateBattleResponse_VALUE, // 8300
    messageType = SSToCS.CreateBattleResponse.class,
    module = "central-server",
    name = "CreateBattleResponseDeserializer")
@MessageDeserializer(
    messageId = SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo_VALUE, // 8229
    messageType = SSToCS.SyncAllBattleInfo.class,
    module = "central-server",
    name = "SyncAllBattleInfoDeserializer")
@MessageDeserializer(
    messageId = SSToCS.MsgID.eMsgToCSFromSS_FinishBattle_VALUE, // 8310
    messageType = SSToCS.FinishBattle.class,
    module = "central-server",
    name = "FinishBattleDeserializer")
@MessageDeserializer(
    messageId = SSToCS.MsgID.eMsgToCSFromSS_UpdateGuideBattleStep_VALUE, // 8231
    messageType = SSToCS.UpGuideBattleStep.class,
    module = "central-server",
    name = "UpGuideBattleStepDeserializer")
@MessageDeserializer(
    messageId = SSToCS.MsgID.eMsgToCSFromSS_AskUserGoHall_VALUE, // 8226
    messageType = SSToCS.AskUserGoHall.class,
    module = "central-server",
    name = "AskUserGoHallDeserializer")
public class CentralServerDeserializerConfig implements DeserializerConfigSource {
}
