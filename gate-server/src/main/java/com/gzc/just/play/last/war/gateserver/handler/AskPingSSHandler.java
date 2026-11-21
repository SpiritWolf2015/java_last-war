package com.gzc.just.play.last.war.gateserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 处理客户端 AskPingSS(16385)：由 GateServer 本地回复 GSToGC.PingRet(1)。
 *
 * 对齐 C++ 原件 {@code cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:93}：
 * GateServer 自己解析 ping 并 PostToGameClient，然后 return——该 return 位于查 m_User2SSInfoMap
 * 之前，因此 ping 从不转发给 SceneServer，且未绑定 SS 的玩家同样能收到回包。
 *
 * 因此本 handler 刻意不查询 guid / nsid / 战斗会话：Unity 客户端
 * {@code NetworkManager.cs:228-236} 的 m_RecvOverCount 每帧递增、只在真收到数据时归零，
 * 连续 200 帧无下行即判定超时并断开。若这里改成先查绑定状态再回包，大厅阶段依然零下行。
 */
// bean 名必须显式指定：scene-server 已存在同名类 AskPingSSHandler（SCENE_SERVER 侧），
// 默认 bean 名均为 askPingSSHandler，会在 all-in-one 的 ComponentScan 下冲突。
@MessageHandler(name = "GateAskPingSSHandler", serverTypes = ServerType.GATE_SERVER,
    peer = MessagePeer.GC)
public class AskPingSSHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(AskPingSSHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GCToSS.AskPingSS askPingSS = null;
        if (message instanceof byte[] bytes) {
            try {
                askPingSS = GCToSS.AskPingSS.parseFrom(bytes);
            } catch (Exception ignore) {
                askPingSS = null;
            }
        } else if (message instanceof GCToSS.AskPingSS ping) {
            askPingSS = ping;
        }

        if (askPingSS == null) {
            LOGGER.error("Failed to parse AskPingSS (GC) message");
            return;
        }

        if (ctx == null || ctx.channel() == null || !ctx.channel().isActive()) {
            LOGGER.warn("AskPingSS ignored: client channel is missing or inactive");
            return;
        }

        // msgid 必须显式设置：GSToGC.MsgID 的首个枚举值是 eMsgToGCFromGS_Begin = 0，
        // proto2 optional enum 的默认值取首个枚举值，不显式设置会让客户端收到 msgId=0 的未知消息。
        GSToGC.PingRet pingRet = GSToGC.PingRet.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet)
            .setTime(askPingSS.getTime())
            .setFlag(1)
            .build();

        NetUtils.sendForwardMsg(ctx, GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE, pingRet.toByteArray());
        LOGGER.debug("Replied PingRet to client (time={})", askPingSS.getTime());
    }

    @Override
    public int getMessageId() {
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE;
    }

    @Override
    public String getName() {
        return "GateAskPingSSHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
