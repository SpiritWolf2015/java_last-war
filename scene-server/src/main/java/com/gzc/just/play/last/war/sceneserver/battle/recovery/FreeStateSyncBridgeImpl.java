package com.gzc.just.play.last.war.sceneserver.battle.recovery;

import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 回生等入口的 Free 状态快照回显桥接，以具名顶层类替代方法引用。
 */
public class FreeStateSyncBridgeImpl implements FreeStateSyncBridge {

    /** 本场移动拒绝状态回显服务。 */
    private final MoveRejectStateSyncService moveRejectStateSyncService;

    public FreeStateSyncBridgeImpl(MoveRejectStateSyncService moveRejectStateSyncService) {
        this.moveRejectStateSyncService = moveRejectStateSyncService;
    }

    @Override
    public void syncFreeState(long objGuid, GameUnit unit) {
        if (moveRejectStateSyncService == null) {
            return;
        }
        moveRejectStateSyncService.sendFreeStateSnapshotNow(objGuid, unit);
    }
}
