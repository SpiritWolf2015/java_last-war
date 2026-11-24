package com.gzc.just.play.last.war.sceneserver.gs;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;

/**
 * 处理 GateServer -> SceneServer 的注册请求（GSToSS.AskRegiste, msgId=16386）。
 *
 * 说明：这条链路用于在 Scene 侧建立 gsid -> Channel 的路由表，从而支持“按GS定向回推”。
 */
@MessageHandler(serverTypes = {ServerType.SCENE_SERVER}, peer = MessagePeer.GS)
public class GateServerHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GateServerHandler.class);

    GateServerManager gateServerManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public GateServerHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public GateServerHandler(GateServerManager gateServerManager) {
        this.gateServerManager = gateServerManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToSS.AskRegiste reg = null;
        if (message instanceof byte[] bytes) {
            try {
                reg = GSToSS.AskRegiste.parseFrom(bytes);
            } catch (Exception ignore) {
                reg = null;
            }
        } else if (message instanceof GSToSS.AskRegiste askRegiste) {
            reg = askRegiste;
        }

        if (reg == null) {
            LOGGER.warn("Failed to parse GSToSS.AskRegiste from message type {}",
                message != null ? message.getClass() : "null");
            return;
        }

        int gsid = reg.getGsid();
        String pwd = reg.getPwd();

        boolean ok = gateServerManager.registerGateServer(ctx.channel(), gsid, pwd);
        if (!ok) {
            LOGGER.warn("GateServer register rejected: gsid={}, remote={}", gsid, ctx.channel().remoteAddress());
            ctx.channel().close();
            return;
        }

        LOGGER.info("GateServer registered: gsid={}, remote={}", gsid, ctx.channel().remoteAddress());
    }

    @Override
    public int getMessageId() {
        return GSToSS.MsgID.eMsgToSSFromGS_AskRegiste_VALUE;
    }

    @Override
    public String getName() {
        return "GateServerHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
