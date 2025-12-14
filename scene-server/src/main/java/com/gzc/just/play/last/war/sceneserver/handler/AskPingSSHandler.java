package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 处理 GC->SS 心跳请求 (16385)，移植 C++ 服务端逻辑：收到 Ping 后回发 PingRet 给对应 GC。
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.SCENE_SERVER})
public class AskPingSSHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(AskPingSSHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToSS.AskPingSS)) {
            logger.warn("Unexpected message type for AskPingSS: {}", message != null ? message.getClass() : "null");
            return;
        }

        GCToSS.AskPingSS ping = (GCToSS.AskPingSS) message;
        logger.debug("SceneServer received AskPingSS time={} msgnum={}", ping.getTime(), ping.getMsgnum());

        Integer gcnid = resolveGcNetId(ctx);
        if (gcnid == null) {
            logger.warn("Cannot reply AskPingSS because gcnid/nsid is missing in channel attributes");
            return;
        }

        try {
            // 构建 PingRet（沿用 C++ CSSUser::GCAskPing 行为）
            GSToGC.PingRet pingRet = GSToGC.PingRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet)
                .setTime(ping.getTime())
                .setFlag(1)
                .build();

            // 通过 OrderPostToGC 经 Gate 转发给对应 GC
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(gcnid)
                .build();

            String otherMsg = new String(pingRet.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE)
                .setOthermsg(otherMsg)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            logger.debug("Replied PingRet to gcnid {} with time {}", gcnid, ping.getTime());
        } catch (Exception e) {
            logger.error("Failed to handle AskPingSS", e);
        }
    }

    private Integer resolveGcNetId(ChannelHandlerContext ctx) {
        AttributeKey<Integer> gcnidKey = AttributeKey.valueOf("gcnid");
        Integer gcnid = ctx.channel().attr(gcnidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Integer> nsidKey = AttributeKey.valueOf("nsid");
        gcnid = ctx.channel().attr(nsidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Long> sessionKey = AttributeKey.valueOf("sessionId");
        Long sessionId = ctx.channel().attr(sessionKey).get();
        if (sessionId != null) {
            return sessionId.intValue();
        }

        return null;
    }

    @Override
    public int getMessageId() {
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE;
    }

    @Override
    public String getName() {
        return "AskPingSSHandler";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}

