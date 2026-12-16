package com.gzc.just.play.last.war.sceneserver.battle.recovery;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** FreeStateSyncBridge（自 BattleRecoveryAppService 拆分出的顶层类型）。 */
@FunctionalInterface
public interface FreeStateSyncBridge {
    void syncFreeState(long objGuid, GameUnit unit);
}
