package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * SceneServer 注册请求（SSToCS.AskRegiste 8194）。
 *
 * 移植 C++ Net/SceneSession.cpp:79 的 Msg_Handle_Init：登记 SS 的监听地址并回
 * CSToSS.AskRegisteRet(16386)。
 */
@MessageHandler(name = "SsAskRegisteHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class SsAskRegisteHandler implements SimpleMessageHandler {

    @Autowired(required = false)
    private SceneServerRegistry sceneServerRegistry;

    private static final Logger LOGGER = LoggerFactory.getLogger(SsAskRegisteHandler.class);

    private static final int MSG_ID = SSToCS.MsgID.eMsgToCSFromSS_AskRegiste_VALUE;

    private static final int RET_MSG_ID = CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet_VALUE;

    /** C++ 里的 GS 基准 id（m_un32GSBaseIdx），当前只有一套 GS，固定为 1 */
    private static final int BASE_GS_ID = 1;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        SSToCS.AskRegiste request;
        if (message instanceof SSToCS.AskRegiste askRegiste) {
            request = askRegiste;
        } else if (message instanceof byte[] bytes) {
            request = SSToCS.AskRegiste.parseFrom(bytes);
        } else if (message instanceof com.google.protobuf.MessageLite messageLite) {
            // 8194 在 GSToCS 命名空间已占用反序列化器（gsid 与 ssid 字段号相同），
            // 这里按 wire 字节重新解析为 SS 语义的消息
            request = SSToCS.AskRegiste.parseFrom(messageLite.toByteArray());
        } else {
            LOGGER.error("Unsupported payload for AskRegiste: {}", message == null ? "null" : message.getClass());
            return;
        }

        int ssid = request.getSsid();
        LOGGER.info("[SsAskRegiste] scene server registered: ssid={}, ip={}, port={}",
            ssid, request.getIp(), request.getPort());

        // 对齐 C++ ICSSSInfo::GetSSID()：把 SS 身份记到连接上，供对账做归属过滤
        SceneServerIdentity.writeSsid(ctx != null ? ctx.channel() : null, ssid);
        // 对齐 C++ CCSKernel::m_pcSSInfoList：登记实例，供建战按实例选路
        if (sceneServerRegistry != null) {
            sceneServerRegistry.register(ssid, ctx != null ? ctx.channel() : null);
        }

        CSToSS.AskRegisteRet response = CSToSS.AskRegisteRet.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet)
            .setRet(0)
            .setTime(System.currentTimeMillis())
            .setBasegsid(BASE_GS_ID)
            .build();
        NetUtils.sendMsg(ctx.channel(), RET_MSG_ID, response);
    }

    @Override
    public int getMessageId() {
        return MSG_ID;
    }

    @Override
    public String getName() {
        return "SsAskRegisteHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
