package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * 标记战斗内玩家离线的 battle 线程命令，替代两个离线 handler 中相同的 lambda。
 */
public class MarkBattleUserOfflineCommand implements BattleCommand {

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    private final long guid;

    private final long now;

    /**
     * 构造离线标记命令。
     *
     * @param enhancedBattleSessionManager 战斗会话管理器
     * @param guid                         玩家 guid
     * @param now                          离线时间戳（毫秒）
     */
    public MarkBattleUserOfflineCommand(EnhancedBattleSessionManager enhancedBattleSessionManager,
        long guid, long now) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.guid = guid;
        this.now = now;
    }

    @Override
    public void execute(BattleSession session) {
        var battle = enhancedBattleSessionManager.getUserBattleInfo(guid);
        if (battle == null || battle.getPlayerInfos() == null) {
            return;
        }
        for (BattleUserInfo u : battle.getPlayerInfos().values()) {
            if (u != null && u.getUserId() == guid) {
                u.setOffline(true);
                u.setReconnected(false);
                u.setOfflineTime(now);
                if (session.getCapabilityBundle().getSightSystem() != null) {
                    session.getCapabilityBundle().getSightSystem().onPlayerDisconnected(guid);
                }
                break;
            }
        }
    }
}
