package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * CS -> SS: OneUserOffline（对齐 C++：通知 SS 清理 guid 的 netinfo，并标记战斗内离线状态）。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyUserOfflineHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyUserOfflineHandler.class);

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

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

        enhancedBattleSessionManager.clearUserNetInfo(guid);
        markBattleUserOffline(guid);

        LOGGER.info("[NETINFO] OneUserOffline: guid={} battleId={}",
            guid,
            msg.hasBattleid() ? msg.getBattleid() : -1);
    }

    private void markBattleUserOffline(long guid) {
        var session = enhancedBattleSessionManager.getUserBattleSession(guid);
        if (session == null) {
            return;
        }

        long now = System.currentTimeMillis();

        // 强 A 形态：离线标记也收口到 battle 线程（避免并发改 BattleUserInfo）。
        session.submitCommand(s -> {
            var battle = enhancedBattleSessionManager.getUserBattleInfo(guid);
            if (battle == null || battle.getPlayerInfos() == null) {
                return;
            }
            for (BattleUserInfo u : battle.getPlayerInfos().values()) {
                if (u != null && u.getUserId() == guid) {
                    u.setOffline(true);
                    u.setReconnected(false);
                    u.setOfflineTime(now);
                    if (s.getSightSystem() != null) {
                        s.getSightSystem().onPlayerDisconnected(guid);
                    }
                    break;
                }
            }
        });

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
