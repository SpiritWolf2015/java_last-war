package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;

/**
 * GS -> SS: UserOffLine（Gate 观测到客户端断开时上报）。
 * 通过 (gsid, usernetid=nsid) 反查 guid，清理 netinfo 并标记 battle 内离线。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.GS)
public class GSUserOfflineHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GSUserOfflineHandler.class);

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Autowired
    private GateServerManager gateServerManager;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToSS.UserOffLine msg;
        if (message instanceof byte[] bytes) {
            msg = GSToSS.UserOffLine.parseFrom(bytes);
        } else if (message instanceof GSToSS.UserOffLine m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        int nsid = msg.getUsernetid();
        Integer gsid = null;
        if (ctx != null && ctx.channel() != null) {
            var info = gateServerManager.getGateServerByChannel(ctx.channel());
            gsid = info != null ? info.getServerId() : null;
        }

        if (gsid == null || nsid <= 0) {
            LOGGER.warn("GSUserOffline missing gsid/nsid: gsid={} nsid={}", gsid, nsid);
            return;
        }

        Long guid = enhancedBattleSessionManager.resolveGuidByNetInfo(gsid, nsid);
        if (guid == null) {
            LOGGER.warn("GSUserOffline cannot resolve guid by netinfo: gsid={}, nsid={}", gsid, nsid);
            return;
        }

        enhancedBattleSessionManager.clearUserNetInfo(guid);
        markBattleUserOffline(guid);
        LOGGER.info("[NETINFO] GSUserOffline: guid={} netInfo=({}, {})", guid, gsid, nsid);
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
        return GSToSS.MsgID.eMsgToSSFromGS_UserOffLine_VALUE;
    }

    @Override
    public String getName() {
        return "GSUserOfflineHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
