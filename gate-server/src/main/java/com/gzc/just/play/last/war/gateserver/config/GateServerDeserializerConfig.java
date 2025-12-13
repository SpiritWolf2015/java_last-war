package com.gzc.just.play.last.war.gateserver.config;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import org.springframework.stereotype.Component;

/**
 * Gate Server Message Deserializer Configuration
 */
@Component
@MessageDeserializer(
    //登录消息
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE,
    messageType = GCToCS.Login.class,
    module = "gate-server",
    name = "GateLoginDeserializer"
)
@MessageDeserializer(
    //CS->GS->client
    messageId = CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC_VALUE,
    messageType = CSToGS.OrderPostToGC.class,
    module = "gate-server",
    name = "OrderPostToGCDeserializer"
)
//-------------注册匹配相关消息：创建/加入/移除/开始/停止匹配队伍（MsgID 8280/8281/8282/8284/8285）start-------------------
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskCreateMatchTeam_VALUE,
    messageType = GCToCS.AskCreateMatchTeam.class,
    module = "gate-server",
    name = "AskCreateMatchTeamDeserializer"
)
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskAddMatchTeam_VALUE,
    messageType = GCToCS.AskAddMatchTeam.class,
    module = "gate-server",
    name = "AskAddMatchTeamDeserializer"
)
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskRemoveMatchTeam_VALUE,
    messageType = GCToCS.AskRemoveMatchTeam.class,
    module = "gate-server",
    name = "AskRemoveMatchTeamDeserializer"
)
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskStartMatch_VALUE,
    messageType = GCToCS.AskStartMatch.class,
    module = "gate-server",
    name = "AskStartMatchDeserializer"
)
@MessageDeserializer(
    messageId = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskStopMatch_VALUE,
    messageType = GCToCS.AskStopMatch.class,
    module = "gate-server",
    name = "AskStopMatchDeserializer"
)
//-------------注册匹配相关消息：创建/加入/移除/开始/停止匹配队伍（MsgID 8280/8281/8282/8284/8285）end-------------------
// SceneServer 直连消息（GC->SS）
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskPingSS.class,
    module = "gate-server",
    name = "AskPingSSDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.AskEnterBattle.class,
    module = "gate-server",
    name = "AskEnterBattleDeserializer"
)
@MessageDeserializer(
    messageId = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
    messageType = com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS.MoveDir.class,
    module = "gate-server",
    name = "MoveDirDeserializer"
)
public class GateServerDeserializerConfig {
}
