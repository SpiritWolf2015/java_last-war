package com.gzc.just.play.last.war.sceneserver.battle.system;

/** UnitMoveSyncState（自 MovementSyncSystem 拆分出的顶层类型）。 */
public class UnitMoveSyncState {
    boolean sentInitialized;

    boolean sentMoving;

    int sentX;

    int sentZ;

    int sentAngle;

    long lastSentAt;
}
