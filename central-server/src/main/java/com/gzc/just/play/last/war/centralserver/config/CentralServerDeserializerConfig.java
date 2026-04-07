package com.gzc.just.play.last.war.centralserver.config;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import org.springframework.stereotype.Component;

/**
 * Central Server Message Deserializer Configuration
 */
@Component
@MessageDeserializer(
    messageId = 8195, // eMsgToCSFromGS_ReportGCMsg
    messageType = GSToCS.ReportGCMsg.class,
    module = "central-server",
    name = "ReportGCMsgDeserializer"
)
@MessageDeserializer(
    messageId = 8194, // eMsgToCSFromGS_AskRegiste
    messageType = GSToCS.AskRegiste.class,
    module = "central-server",
    name = "AskRegisteDeserializer"
)
@MessageDeserializer(
    messageId = SSToCS.MsgID.eMsgToCSFromSS_CreateBattleResponse_VALUE, // 8300
    messageType = SSToCS.CreateBattleResponse.class,
    module = "central-server",
    name = "CreateBattleResponseDeserializer"
)
@MessageDeserializer(
    messageId = SSToCS.MsgID.eMsgToCSFromSS_FinishBattle_VALUE, // 8310
    messageType = SSToCS.FinishBattle.class,
    module = "central-server",
    name = "FinishBattleDeserializer"
)
public class CentralServerDeserializerConfig {
}

