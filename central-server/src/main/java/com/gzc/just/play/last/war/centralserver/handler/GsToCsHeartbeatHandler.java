package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.heartbeat.HeartbeatTime;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

/**
 * GS -> CS 心跳：收到 {@code GSToCS.Asking}(8193) 后回 {@code CSToGS.AskPing}(24577)。
 *
 * 移植 C++：GateServer `CGSKernel::CheckCSConnect()`
 * （`cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread.cpp:119-127`）发请求，
 * CentralServer `CCSKernel::OnMsgFromGS_AskPing()`
 * （`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:198-206`）回响应。
 *
 * 只注册在 CENTRAL_SERVER、peer=GS：8193 同时也是 `SSToCS.AskPing`(SS→CS) 与
 * `GCToCS.AskLogin`(客户端登录)，必须按 (发送方 namespace, msgId) 分表，不能一个 handler 通吃。
 */
@MessageHandler(
    name = "GsToCsHeartbeatHandler",
    serverTypes = {ServerType.CENTRAL_SERVER},
    peer = MessagePeer.GS)
public class GsToCsHeartbeatHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GsToCsHeartbeatHandler.class);

    private static final int REQUEST_ID = GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE;   // 8193

    private static final int RESPONSE_ID = CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE; // 24577

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        long remoteTime = HeartbeatTime.extract(message, GSToCS.Asking.getDefaultInstance());
        LOGGER.debug("Received GS heartbeat ping from {} (remoteTime={})", ctx.channel().remoteAddress(), remoteTime);

        CSToGS.AskPing pong = CSToGS.AskPing.newBuilder()
            .setMgsid(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet)
            .setTime(remoteTime)
            .build();

        // 心跳响应走 acceptor 的 addNettyCodec（长度含自身4字节），与对端
        // ServerToServerMessageDecoder（lengthAdjustment=-4）约定一致。
        NetUtils.sendMsg(ctx.channel(), RESPONSE_ID, pong);
    }

    @Override
    public int getMessageId() {
        return REQUEST_ID;
    }

    @Override
    public String getName() {
        return "GsToCsHeartbeatHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
