package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 动作状态同步系统：对齐 C++ {@code CSSBattle::SyncState + CSSGameUnit::ConstructObjStateMsg}。
 * <p>
 * 当前优先补齐：DeadState / ReliveState（回生中间态）以及从这些中间态恢复后的 FreeState。
 * <p>
 * 说明：Java 已有 {@link MovementSyncSystem} 负责高频 Free/Run 同步；本类只补“状态切换”缺口，
 * 避免客户端在死亡/回生阶段缺表现。
 */
public class ActionStateSyncSystem {

    private enum State {
        NONE,
        DEAD,
        RELIVING
    }

    private final BattleSession session;
    private final SightSystem sightSystem;

    /** objGuid -> last synced special state */
    private final ConcurrentHashMap<Long, State> lastState = new ConcurrentHashMap<>();

    public ActionStateSyncSystem(BattleSession session, SightSystem sightSystem) {
        this.session = session;
        this.sightSystem = sightSystem;
    }

    public void onUnitRemoved(long objGuid) {
        if (objGuid > 0) {
            lastState.remove(objGuid);
        }
    }

    /**
     * 每 tick 调用：如果检测到 Dead/Reliving 相关状态变化，则向“可见 watcher”发送对应消息。
     */
    public void syncIfNeeded(GameUnit unit) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        // 需要有发送能力
        if (session.getBattleOutboundInternal() == null && session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        State current = resolveState(unit);
        State prev = lastState.getOrDefault(objGuid, State.NONE);

        if (current == prev) {
            return;
        }

        // 状态进入：优先补齐 Dead/Reliving 的专用协议
        if (current == State.RELIVING) {
            sendReliveStateToVisibleWatchers(unit);
        } else if (current == State.DEAD) {
            sendDeadStateToVisibleWatchers(unit);
        }

        // 状态退出：对齐 C++ EndAction_Reliving -> BeginAction_Free -> SyncState
        if ((prev == State.RELIVING || prev == State.DEAD) && current == State.NONE) {
            sendFreeStateToVisibleWatchers(unit);
        }

        lastState.put(objGuid, current);
    }

    /**
     * 对齐 C++ 的构造：如果需要给某个 watcher 补发“当前 SyncState 快照”，用这个方法。
     * <p>
     * 典型场景：对象 Appear 进某个 watcher 视野时（补发快照）。
     */
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || unit == null) {
            return;
        }
        if (session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        // 构造通用 pos/dir
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = BattleMath.calcAngleDeg(unit.getDirection());

        // 仅补齐当前“缺口最大”的几个状态：Reliving/Dead/Free/Run
        if (unit.isReliving()) {
            GSToGC.NotifyGameObjectReliveState msg = GSToGC.NotifyGameObjectReliveState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReliveState)
                    .setGuid(objGuid)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .build();
            session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReliveState_VALUE, msg.toByteArray());
            return;
        }

        if (unit.isDead()) {
            GSToGC.DeadState msg = GSToGC.DeadState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDeadState)
                    .setObjguid(objGuid)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setSpot(false)
                    .build();
            session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDeadState_VALUE, msg.toByteArray());
            return;
        }

        if (unit.isMoving()) {
            int moveSpeed = (int) Math.max(0, Math.round(unit.getMoveSpeed()));
            GSToGC.RunningState msg = GSToGC.RunningState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState)
                    .setObjguid(objGuid)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setMovespeed(moveSpeed)
                    .build();
            session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState_VALUE, msg.toByteArray());
            return;
        }

        GSToGC.FreeState msg = GSToGC.FreeState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
                .setObjguid(objGuid)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();
        session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE, msg.toByteArray());
    }

    private State resolveState(GameUnit unit) {
        // 对齐 C++：Reliving 属于独立动作状态，优先级高于 Dead。
        if (unit.isReliving()) {
            return State.RELIVING;
        }
        if (unit.isDead()) {
            return State.DEAD;
        }
        return State.NONE;
    }

    private void sendDeadStateToVisibleWatchers(GameUnit unit) {
        long objGuid = unit.getObjectId();
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = BattleMath.calcAngleDeg(unit.getDirection());

        GSToGC.DeadState msg = GSToGC.DeadState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDeadState)
                .setObjguid(objGuid)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setSpot(false)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDeadState_VALUE, msg);
        } else if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDeadState_VALUE);
        }
    }

    private void sendReliveStateToVisibleWatchers(GameUnit unit) {
        long objGuid = unit.getObjectId();
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = BattleMath.calcAngleDeg(unit.getDirection());

        GSToGC.NotifyGameObjectReliveState msg = GSToGC.NotifyGameObjectReliveState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReliveState)
                .setGuid(objGuid)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReliveState_VALUE, msg);
        } else if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReliveState_VALUE);
        }
    }

    private void sendFreeStateToVisibleWatchers(GameUnit unit) {
        long objGuid = unit.getObjectId();
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = BattleMath.calcAngleDeg(unit.getDirection());

        GSToGC.FreeState msg = GSToGC.FreeState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
                .setObjguid(objGuid)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE, msg);
        } else if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE);
        }
    }
}
