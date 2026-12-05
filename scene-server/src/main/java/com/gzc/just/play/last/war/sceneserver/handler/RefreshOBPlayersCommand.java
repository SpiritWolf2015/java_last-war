package com.gzc.just.play.last.war.sceneserver.handler;

import java.util.ArrayList;
import java.util.HashSet;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

/**
 * 刷新旁观者（OB）列表的 battle 线程命令，以具名顶层类替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class RefreshOBPlayersCommand implements BattleCommand {

    private final HashSet<Long> obPlayers;

    /**
     * 构造 OB 刷新命令。
     *
     * @param obPlayers 本次下发的旁观者 guid 集合
     */
    public RefreshOBPlayersCommand(HashSet<Long> obPlayers) {
        this.obPlayers = obPlayers;
    }

    @Override
    public void execute(BattleSession session) {
        // 1) 清理旧 OB（以本次下发为准）
        var allPlayers = new ArrayList<>(session.getCapabilityBundle().getPlayerToHeroObjGuidMap().keySet());
        for (Long p : allPlayers) {
            if (p == null || p <= 0) {
                continue;
            }
            if (session.getCapabilityBundle().isPlayerObserver(p) && !obPlayers.contains(p)) {
                session.getCapabilityBundle().setPlayerObserver(p, false);
            }
        }

        // 2) 设置新 OB：确保进入 watcher 集合（允许 heroObjGuid==0）
        for (Long p : obPlayers) {
            if (p == null || p <= 0) {
                continue;
            }
            session.getCapabilityBundle().bindPlayerHeroObjGuid(p, 0L);
            session.getCapabilityBundle().setPlayerObserver(p, true);

            // 对齐 C++ CSSBattle::SyncOBSystems：调用 AddISSUserToSight(piUser, eGOCamp_AllPeace, TRUE)
            session.getCapabilityBundle().getSightSystem().addUserToSight(p, GameObjectCamp.ALL_PEACE, true);
        }
    }
}
