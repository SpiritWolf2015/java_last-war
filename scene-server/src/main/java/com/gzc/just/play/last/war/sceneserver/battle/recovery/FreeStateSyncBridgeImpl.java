package com.gzc.just.play.last.war.sceneserver.battle.recovery;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 回生等入口的 Free 状态快照回显桥接，以具名顶层类替代方法引用。
 */
public class FreeStateSyncBridgeImpl implements BattleRecoveryAppUtils.FreeStateSyncBridge {

    @Override
    public void syncFreeState(BattleSession session, long objGuid, GameUnit unit) {
        if (session == null || session.getMoveRejectStateSyncService() == null) {
            return;
        }
        session.getMoveRejectStateSyncService().sendFreeStateSnapshotNow(session, objGuid, unit);
    }
}
