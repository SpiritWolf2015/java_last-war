package com.gzc.just.play.last.war.sceneserver.handler;

import java.util.ArrayList;
import java.util.HashSet;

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

/**
 * CS -> SS：NotifyOBUser
 * <p>
 * 对齐 C++：OB/旁观者不参与选人/加载流程，但需要能进入 battle 的 watcher 集合并具备上帝视角。
 * <p>
 * 本消息用于在 battle 运行过程中刷新 OB 列表。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyOBUserHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyOBUserHandler.class);

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyOBUser msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyOBUser.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyOBUser m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        long battleId = msg.hasBattleid() ? msg.getBattleid() : 0L;
        if (battleId <= 0) {
            LOGGER.warn("NotifyOBUser missing battleId");
            return;
        }

        var session =
            enhancedBattleSessionManager != null ? enhancedBattleSessionManager.getBattleSession(battleId) : null;
        if (session == null) {
            LOGGER.warn("NotifyOBUser ignored: battle session not found, battleId={}", battleId);
            return;
        }

        HashSet<Long> obPlayers = new HashSet<>();
        for (CSToSS.NotifyOBUser.OBPosInfo info : msg.getObinfoList()) {
            long guid = info != null && info.hasGuid() ? info.getGuid() : 0L;
            if (guid > 0) {
                obPlayers.add(guid);
            }
        }

        session.submitCommand(s -> {
            // 1) 清理旧 OB（以本次下发为准）
            var allPlayers = new ArrayList<>(s.getPlayerToHeroObjGuidMap().keySet());
            for (Long p : allPlayers) {
                if (p == null || p <= 0) {
                    continue;
                }
                if (s.isPlayerObserver(p) && !obPlayers.contains(p)) {
                    s.setPlayerObserver(p, false);
                }
            }

            // 2) 设置新 OB：确保进入 watcher 集合（允许 heroObjGuid==0）
            for (Long p : obPlayers) {
                if (p == null || p <= 0) {
                    continue;
                }
                s.bindPlayerHeroObjGuid(p, 0L);
                s.setPlayerObserver(p, true);

                // 对齐 C++ CSSBattle::SyncOBSystems：调用 AddISSUserToSight(piUser, eGOCamp_AllPeace, TRUE)
                s.getSightSystem().addUserToSight(p,
                    com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.ALL_PEACE, true);
            }
        });

        if (LOGGER.isInfoEnabled()) {
            LOGGER.info("NotifyOBUser applied: battleId={}, obCount={}", battleId, obPlayers.size());
        }
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyOBUser_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyOBUserHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
