package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.HashMap;
import java.util.Map;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillStateService;

/**
 * 技能态同步系统：对齐 C++ {@code CSSBattle::SyncState + CSSGameUnit::ConstructObjStateMsg}
 * 中的 {@code PrepareSkill/Releasing/Using/Lasting} 四类状态下行。
 * <p>
 * 说明：Java 的技能状态机在 {@link com.gzc.just.play.last.war.sceneserver.skill.Skill} 内推进；
 * 该系统只负责把“技能态状态变化”同步给当前可见 watcher（AOI 定向发送）。
 */
public class SkillStateSyncSystem implements InBattleService {

    private static final class Snapshot {
        private final SkillState state;

        private final int skillId;

        private final long tarGuid;

        private Snapshot(SkillState state, int skillId, long tarGuid) {
            this.state = state;
            this.skillId = skillId;
            this.tarGuid = tarGuid;
        }

        private boolean sameAs(Snapshot other) {
            if (other == null) {
                return false;
            }
            return this.state == other.state && this.skillId == other.skillId && this.tarGuid == other.tarGuid;
        }
    }

    private final BattleNotifyGateway notifyGateway;

    private final BattleIdentityAccess identity;

    private final SightSystem sightSystem;

    /** objGuid -> 上一次下发的技能快照 */
    private final Map<Long, Snapshot> lastSent = new HashMap<>();

    public SkillStateSyncSystem(BattleNotifyGateway notifyGateway,
        BattleIdentityAccess identity, SightSystem sightSystem) {
        this.notifyGateway = notifyGateway;
        this.identity = identity;
        this.sightSystem = sightSystem;
    }

    public void onUnitRemoved(long objGuid) {
        if (objGuid > 0) {
            lastSent.remove(objGuid);
        }
    }

    public void syncIfNeeded(GameUnit unit) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        // 需要有发送能力
        if (notifyGateway.getBattleOutboundInternal() == null
            && notifyGateway.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        // 死亡/回生阶段不下发技能态
        if (unit.isDead() || unit.isReliving()) {
            lastSent.remove(objGuid);
            return;
        }

        Snapshot cur = normalize(unit.getSkillSyncState(), unit.getSkillSyncSkillId(), unit.getSkillSyncTargetGuid());
        Snapshot prev = lastSent.get(objGuid);

        if (prev != null && cur.sameAs(prev)) {
            return;
        }

        // 进入/切换技能态：发送对应协议
        if (cur.state != null && SkillStateService.isRunning(cur.state)) {
            sendSkillStateToVisibleWatchers(unit, cur);
        }

        // 退出技能态：对齐 C++ BeginAction_Free -> SyncState
        if (prev != null && prev.state != null && SkillStateService.isRunning(prev.state)
            && (cur.state == null || !SkillStateService.isRunning(cur.state))) {
            sendFreeStateToVisibleWatchers(unit);
        }

        if (cur.state == null || (!SkillStateService.isRunning(cur.state) && cur.skillId <= 0 && cur.tarGuid <= 0)) {
            lastSent.remove(objGuid);
        } else {
            lastSent.put(objGuid, cur);
        }
    }

    /**
     * 对齐 C++：对象刚进入某 watcher 视野时，补发其“当前技能态”快照。
     */
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || unit == null) {
            return;
        }
        if (notifyGateway.getBattleUnicastOutboundInternal() == null) {
            return;
        }
        if (unit.isDead() || unit.isReliving()) {
            return;
        }

        Snapshot cur = normalize(unit.getSkillSyncState(), unit.getSkillSyncSkillId(), unit.getSkillSyncTargetGuid());
        if (cur.state == null || !SkillStateService.isRunning(cur.state)) {
            return;
        }

        Message msg = buildMessage(unit, cur);
        int msgIdValue = resolveMsgIdValue(cur.state);
        if (msg == null || msgIdValue <= 0) {
            return;
        }
        notifyGateway.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, msgIdValue, msg.toByteArray());
    }

    private Snapshot normalize(SkillState state, int skillId, long tar) {
        SkillState s = state;
        if (s == null || !SkillStateService.isRunning(s)) {
            s = SkillState.FREE;
        }
        int sid = Math.max(0, skillId);
        long t = Math.max(0, tar);
        return new Snapshot(s, sid, t);
    }

    private void sendSkillStateToVisibleWatchers(GameUnit unit, Snapshot snap) {
        long objGuid = unit.getObjectId();
        Message msg = buildMessage(unit, snap);
        int msgIdValue = resolveMsgIdValue(snap.state);
        if (msg == null || msgIdValue <= 0) {
            return;
        }

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, msgIdValue, msg);
            return;
        }

        // fallback：战斗广播（理论上不会发生：battle 内系统已接入 sightSystem）
        if (notifyGateway.getBattleOutboundInternal() != null) {
            notifyGateway.getBattleOutboundInternal().broadcast(identity.getBattleId(), msg, msgIdValue);
        }
    }

    private Message buildMessage(GameUnit unit, Snapshot snap) {
        long objGuid = unit.getObjectId();
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = BattleMath.calcAngleRadTimes10000(GameObjectService.getDirection(unit));

        if (snap.state == SkillState.PREPARING) {
            int speed = (int) Math.max(0, Math.round(GameUnitService.getMoveSpeed(unit)));
            return GSToGC.PrepareSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState)
                .setObjguid(objGuid)
                .setSkillid(snap.skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(snap.tarGuid)
                .setSpeed(speed)
                .build();
        }

        if (snap.state == SkillState.RELEASING) {
            return GSToGC.ReleasingSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReleaseSkillState)
                .setObjguid(objGuid)
                .setSkillid(snap.skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(snap.tarGuid)
                .build();
        }

        if (snap.state == SkillState.USING) {
            return GSToGC.UsingSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState)
                .setObjguid(objGuid)
                .setSkillid(snap.skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(snap.tarGuid)
                .build();
        }

        if (snap.state == SkillState.LASTING) {
            return GSToGC.LastingSkillState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectLastingSkillState)
                .setObjguid(objGuid)
                .setSkillid(snap.skillId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarguid(snap.tarGuid)
                .build();
        }

        return null;
    }

    private int resolveMsgIdValue(SkillState state) {
        if (state == SkillState.PREPARING) {
            return GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState_VALUE;
        }
        if (state == SkillState.RELEASING) {
            return GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReleaseSkillState_VALUE;
        }
        if (state == SkillState.USING) {
            return GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE;
        }
        if (state == SkillState.LASTING) {
            return GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectLastingSkillState_VALUE;
        }
        return 0;
    }

    private void sendFreeStateToVisibleWatchers(GameUnit unit) {
        long objGuid = unit.getObjectId();
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = BattleMath.calcAngleRadTimes10000(GameObjectService.getDirection(unit));

        GSToGC.FreeState msg = GSToGC.FreeState.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
            .setObjguid(objGuid)
            .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
            .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
            .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE,
                msg);
        } else if (notifyGateway.getBattleOutboundInternal() != null) {
            notifyGateway.getBattleOutboundInternal().broadcast(identity.getBattleId(), msg,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE);
        }
    }
}
