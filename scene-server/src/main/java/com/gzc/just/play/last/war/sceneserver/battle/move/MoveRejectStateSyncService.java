package com.gzc.just.play.last.war.sceneserver.battle.move;

import java.util.HashMap;
import java.util.Map;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 移动拒绝状态回显服务：承接 MoveDir/MoveTar 被拒绝后的节流、状态快照构包与广播。
 *
 * <p>per-battle 实例：节流时间戳随战斗生命周期，由 BattleSessionRuntimeFactory 每场 new 并注入
 * BattleSession，只被本战斗的 owner 线程读写，因此容器用普通 HashMap。
 */
public class MoveRejectStateSyncService implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final SkillStateService skillStateService = new SkillStateService();

    private final Map<String, Long> moveRejectStateSyncAt = new HashMap<>();

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    public MoveRejectStateSyncService(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }

    /**
     * 输入被拒绝后，显式做一次状态回显（USING/RELEASING/... 或 Free）并节流，压低客户端表现抖动。
     */
    public void syncRejectedMoveStateIfNeeded(BattleSession session,
        long playerGuid,
        long objGuid,
        GameUnit unit) {
        if (session == null || unit == null || objGuid <= 0 || playerGuid <= 0) {
            return;
        }

        long now = System.currentTimeMillis();
        String throttleKey = buildMoveRejectStateThrottleKey(playerGuid, unit);
        long last = moveRejectStateSyncAt.getOrDefault(throttleKey, 0L);
        if (now - last < BattleMoveConsts.MOVE_REJECT_STATE_SYNC_INTERVAL_MS) {
            return;
        }
        moveRejectStateSyncAt.put(throttleKey, now);

        if (gameUnitQueryService.isInSkillSyncState(unit)) {
            sendSkillStateSnapshotNow(session, objGuid, unit);
            return;
        }

        sendFreeStateSnapshotNow(session, objGuid, unit);
    }

    public void sendFreeStateSnapshotNow(BattleSession session, long objGuid, GameUnit unit) {
        if (session == null || unit == null || objGuid <= 0) {
            return;
        }

        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg((int) Math.round(Math.toDegrees(gameUnitQueryService.getDirectionAngle(unit))));

        GSToGC.FreeState free = GSToGC.FreeState.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
            .setObjguid(objGuid)
            .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
            .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
            .build();

        sendToVisibleWatchersOrBroadcast(session, objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE,
            free);
    }

    private String buildMoveRejectStateThrottleKey(long playerGuid, GameUnit unit) {
        int stateBucket;
        if (unit != null && gameUnitQueryService.isInSkillSyncState(unit)) {
            SkillState state = unit.getSkillSyncState();
            if (state == SkillState.PREPARING) {
                stateBucket = 1;
            } else if (state == SkillState.RELEASING) {
                stateBucket = 2;
            } else if (state == SkillState.USING) {
                stateBucket = 3;
            } else {
                stateBucket = 4;
            }
        } else {
            stateBucket = 10;
        }
        return playerGuid + ":" + stateBucket;
    }

    private void sendSkillStateSnapshotNow(BattleSession session, long objGuid, GameUnit unit) {
        SkillState state = unit.getSkillSyncState();
        if (state == null || !skillStateService.isRunning(state)) {
            sendFreeStateSnapshotNow(session, objGuid, unit);
            return;
        }

        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg((int) Math.round(Math.toDegrees(gameUnitQueryService.getDirectionAngle(unit))));
        int skillId = Math.max(0, unit.getSkillSyncSkillId());
        long tarGuid = Math.max(0L, unit.getSkillSyncTargetGuid());

        Message msg;
        int msgId;
        if (state == SkillState.PREPARING) {
            msg = GSToGC.PrepareSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState)
                .setObjguid(objGuid)
                .setSkillid(skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(tarGuid)
                .setSpeed((int) Math.max(0, Math.round(gameUnitQueryService.getMoveSpeed(unit))))
                .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState_VALUE;
        } else if (state == SkillState.RELEASING) {
            msg = GSToGC.ReleasingSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReleaseSkillState)
                .setObjguid(objGuid)
                .setSkillid(skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(tarGuid)
                .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReleaseSkillState_VALUE;
        } else if (state == SkillState.USING) {
            msg = GSToGC.UsingSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState)
                .setObjguid(objGuid)
                .setSkillid(skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(tarGuid)
                .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE;
        } else if (state == SkillState.LASTING) {
            msg = GSToGC.LastingSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectLastingSkillState)
                .setObjguid(objGuid)
                .setSkillid(skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(tarGuid)
                .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectLastingSkillState_VALUE;
        } else {
            sendFreeStateSnapshotNow(session, objGuid, unit);
            return;
        }

        sendToVisibleWatchersOrBroadcast(session, objGuid, msgId, msg);
    }

    private void sendToVisibleWatchersOrBroadcast(BattleSession session, long objGuid, int msgId, Message msg) {
        if (session.getCapabilityBundle().getSightSystem() != null) {
            session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(objGuid, msgId, msg);
            return;
        }
        if (enhancedBattleSessionManager != null) {
            enhancedBattleSessionManager.broadcastToBattle(session.getCapabilityBundle().getBattleId(), msg, msgId);
            return;
        }
        if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(session.getCapabilityBundle().getBattleId(), msg, msgId);
        }
    }

    private int normalizeAngleDeg(int angle) {
        angle %= 360;
        if (angle < 0) {
            angle += 360;
        }
        return angle;
    }
}
