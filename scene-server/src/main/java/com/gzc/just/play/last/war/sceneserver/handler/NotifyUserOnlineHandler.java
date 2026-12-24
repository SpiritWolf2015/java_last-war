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
 * CS -> SS: OneUserOnline（对齐 C++：通知 SS 更新 guid -> (gsid,gcnid)）。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyUserOnlineHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyUserOnlineHandler.class);

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyUserOnlineHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyUserOnlineHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyUserOnline msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyUserOnline.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyUserOnline m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        long guid = msg.getUserguid();
        if (guid <= 0 || !msg.hasUsernetinfo()) {
            LOGGER.warn("OneUserOnline missing guid/netinfo: guid={} hasNetInfo={}", guid, msg.hasUsernetinfo());
            return;
        }

        var net = msg.getUsernetinfo();
        if (!net.hasN32GSID() || !net.hasN32GCNSID()) {
            LOGGER.warn("OneUserOnline missing gsid/gcnid: guid={} netInfo={}", guid, net);
            return;
        }

        enhancedBattleSessionManager.submitGlobalCommand(new UpdateUserNetInfoCommand(
            enhancedBattleSessionManager, guid, net.getN32GSID(), net.getN32GCNSID()));
        LOGGER.info("[NETINFO] OneUserOnline: guid={} battleId={} netInfo=({}, {})",
            guid,
            msg.hasBattleid() ? msg.getBattleid() : -1,
            net.getN32GSID(),
            net.getN32GCNSID());
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_OneUserOnline_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyUserOnlineHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
