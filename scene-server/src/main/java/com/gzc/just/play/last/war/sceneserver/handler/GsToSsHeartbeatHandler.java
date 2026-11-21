package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.heartbeat.HeartbeatTime;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;

/**
 * GS -> SS 心跳：收到 {@code GSToSS.AskPing}(16385) 后回 {@code SSToGS.AskPingRet}(24577)。
 *
 * 移植 C++：GateServer `CGSKernel::CheckSSConnect()`
 * （`cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread.cpp:132-147`）发 `GSToSS::AskPing`
 * ——**不是** 8193；Scene 回 `SSToGS::AskPingRet`，Gate 侧
 * `GSKernel_MainThread_SSMsgHandler.cpp:39` 收尾并 `ResetPing()`。
 *
 * 只注册在 SCENE_SERVER、peer=GS：16385 同时也是 `GCToSS.AskPingSS`(客户端 ping) 与
 * `CSToSS.AskPingRet`(CS→SS)，必须按 (发送方 namespace, msgId) 分表。
 */
@MessageHandler(
    name = "GsToSsHeartbeatHandler",
    serverTypes = {ServerType.SCENE_SERVER},
    peer = MessagePeer.GS)
public class GsToSsHeartbeatHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GsToSsHeartbeatHandler.class);

    private static final int REQUEST_ID = GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE;      // 16385

    private static final int RESPONSE_ID = SSToGS.MsgID.eMsgToGSFromSS_AskPingRet_VALUE;  // 24577

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        long remoteTime = HeartbeatTime.extract(message, GSToSS.AskPing.getDefaultInstance());
        LOGGER.debug("Received GS heartbeat ping from {} (remoteTime={})", ctx.channel().remoteAddress(), remoteTime);

        SSToGS.AskPingRet pong = SSToGS.AskPingRet.newBuilder()
            .setMgsid(SSToGS.MsgID.eMsgToGSFromSS_AskPingRet)
            .setTime(remoteTime)
            .build();

        NetUtils.sendMsg(ctx.channel(), RESPONSE_ID, pong);
    }

    @Override
    public int getMessageId() {
        return REQUEST_ID;
    }

    @Override
    public String getName() {
        return "GsToSsHeartbeatHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
