package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.process.ClearUserNetInfoCommand;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetOfflineMarkSink;

/**
 * CS -> SS: OneUserOffline（对齐 C++：通知 SS 清理 guid 的 netinfo，并标记战斗内离线状态）。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyUserOfflineHandler implements SimpleMessageHandler, UserNetOfflineMarkSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyUserOfflineHandler.class);

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyUserOfflineHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyUserOfflineHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyUserOffline msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyUserOffline.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyUserOffline m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        long guid = msg.getUserguid();
        if (guid <= 0) {
            LOGGER.warn("OneUserOffline missing guid: {}", guid);
            return;
        }

        enhancedBattleSessionManager.submitGlobalCommand(
            new ClearUserNetInfoCommand(enhancedBattleSessionManager, this, guid));

        LOGGER.info("[NETINFO] OneUserOffline: guid={} battleId={}",
            guid,
            msg.hasBattleid() ? msg.getBattleid() : -1);
    }

    /** 在进程全局 actor 线程内把离线标记投递给目标战斗线程。 */
    @Override
    public void markBattleUserOfflineInOwnerThread(long guid) {
        var session = enhancedBattleSessionManager.getUserBattleSession(guid);
        if (session == null) {
            return;
        }
        long now = System.currentTimeMillis();
        // 强 A 形态：离线标记也收口到 battle 线程（避免并发改 BattleUserInfo）。
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：离线通知入站连接虚拟线程 → 每战斗 actor 线程
        session.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE,
            new MarkBattleUserOfflineCommand(enhancedBattleSessionManager, guid, now));
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_OneUserOffline_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyUserOfflineHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
