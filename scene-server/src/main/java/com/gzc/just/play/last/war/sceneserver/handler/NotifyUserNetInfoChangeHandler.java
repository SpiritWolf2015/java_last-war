package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.UpdateUserNetInfoCommand;

/**
 * CS -> SS: NotifyUsetNetInfoChange（对齐 C++：netinfo 变更/重连后迁移）。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyUserNetInfoChangeHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyUserNetInfoChangeHandler.class);

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyUserNetInfoChangeHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyUserNetInfoChangeHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyUsetNetInfoChange msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyUsetNetInfoChange.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyUsetNetInfoChange m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        long guid = msg.getGuid();
        if (guid <= 0 || !msg.hasNetinfo()) {
            LOGGER.warn("NotifyUsetNetInfoChange missing guid/netinfo: guid={} hasNetInfo={}", guid, msg.hasNetinfo());
            return;
        }

        var net = msg.getNetinfo();
        if (!net.hasN32GSID() || !net.hasN32GCNSID()) {
            LOGGER.warn("NotifyUsetNetInfoChange missing gsid/gcnid: guid={} netInfo={}", guid, net);
            return;
        }

        enhancedBattleSessionManager.submitGlobalCommand(new UpdateUserNetInfoCommand(
            enhancedBattleSessionManager, guid, net.getN32GSID(), net.getN32GCNSID()));
        LOGGER.info("[NETINFO] NetInfoChange: guid={} netInfo=({}, {})", guid, net.getN32GSID(), net.getN32GCNSID());
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyUsetNetInfoChange_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyUserNetInfoChangeHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
