package com.gzc.just.play.last.war.sceneserver.handler;

import java.util.HashSet;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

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

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyOBUserHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyOBUserHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }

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

        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：观战名单刷新入站连接虚拟线程 → 每战斗 actor 线程
        session.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, new RefreshOBPlayersCommand(obPlayers));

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
