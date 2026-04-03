package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.google.protobuf.Message;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;





/**
 * 战斗协议通知服务。
 * <p>
 * 聚合 BattleSession 中的 notify* 下行协议构包与 AOI/广播路由，
 * BattleSession 仅保留 battle 线程边界和对外 facade。
 */
public class BattleNotifyService {

    private final BattleSession session;
    private final SightSystem sightSystem;

    public BattleNotifyService(BattleSession session, SightSystem sightSystem) {
        this.session = session;
        this.sightSystem = sightSystem;
    }

    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        if (guid <= 0 || effectId <= 0 || beginPos == null || dir == null || !hasOutbound()) {
            return;
        }

        int x = (int) Math.round(beginPos.getX());
        int z = (int) Math.round(beginPos.getZ());
        int angle = BattleMath.calcAngleDeg(dir);

        GSToGC.NotifySkillModelStartForceMove msg = GSToGC.NotifySkillModelStartForceMove.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove)
                .setGuid(guid)
                .setEffectid(effectId)
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setPod(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setSpeed(speed)
                .build();

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove_VALUE, msg);
    }

    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        if (guid <= 0 || effectId <= 0 || pos == null || !hasOutbound()) {
            return;
        }

        int x = (int) Math.round(pos.getX());
        int z = (int) Math.round(pos.getZ());

        GSToGC.NotifySkillModelStartForceMoveStop msg = GSToGC.NotifySkillModelStartForceMoveStop.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop)
                .setGuid(guid)
                .setEffectid(effectId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .build();

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop_VALUE, msg);
    }

    public void notifySkillModelStartForceMoveTeleport(long guid,
                                                       int effectId,
                                                       Position beginPos,
                                                       Vector3 beginDir,
                                                       Position tarPos) {
        if (guid <= 0 || effectId <= 0 || beginPos == null || tarPos == null || !hasOutbound()) {
            return;
        }

        int bx = (int) Math.round(beginPos.getX());
        int bz = (int) Math.round(beginPos.getZ());
        int tx = (int) Math.round(tarPos.getX());
        int tz = (int) Math.round(tarPos.getZ());
        int angle = BattleMath.calcAngleDeg(beginDir);

        GSToGC.NotifySkillModelStartForceMoveTeleport msg = GSToGC.NotifySkillModelStartForceMoveTeleport.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport)
                .setGuid(guid)
                .setEffectid(effectId)
                .setBeginpos(GSToGC.Pos.newBuilder().setX(bx).setZ(bz).build())
                .setBegindir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarpos(GSToGC.Pos.newBuilder().setX(tx).setZ(tz).build())
                .build();

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport_VALUE, msg);
    }

    public void notifySkillModelEmit(long guid,
                                     int effectId,
                                     int uniqueId,
                                     Vector3 dir,
                                     long targetGuid,
                                     Position targetPos,
                                     boolean ifAbsorbSkill) {
        if (guid <= 0 || effectId <= 0 || uniqueId <= 0 || dir == null) {
            return;
        }

        int angle = BattleMath.calcAngleDeg(dir);
        GSToGC.EmitSkill.Builder b = GSToGC.EmitSkill.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setIfAbsorbSkill(ifAbsorbSkill);

        if (targetGuid > 0) {
            b.setTarguid(targetGuid);
        }
        if (targetPos != null) {
            b.setTarpos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(targetPos.getX()))
                    .setZ((int) Math.round(targetPos.getZ()))
                    .build());
        }

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit_VALUE, b.build());
    }

    public void notifySkillModelEmitDestroy(long anchorGuid, int uniqueId) {
        if (anchorGuid <= 0 || uniqueId <= 0) {
            return;
        }

        GSToGC.DestroyEmitEffect msg = GSToGC.DestroyEmitEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy)
                .setUniqueid(uniqueId)
                .build();

        sendToVisibleOrBroadcast(anchorGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy_VALUE, msg);
    }

    public void notifySkillModelEmitTurn(long guid, int effectId, int projectileId) {
        if (guid <= 0 || effectId <= 0 || projectileId <= 0) {
            return;
        }

        GSToGC.NotifySkillModelEmitTurn msg = GSToGC.NotifySkillModelEmitTurn.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn)
                .setGuid(guid)
                .setEffectid(effectId)
                .setProgectid(projectileId)
                .build();

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn_VALUE, msg);
    }

    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        if (casterGuid <= 0 || effectId <= 0 || targetGuid <= 0 || !hasOutbound()) {
            return;
        }


        GSToGC.HitTar msg = GSToGC.HitTar.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelHitTarget)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setTarguid(targetGuid)
                .build();

        sendToVisibleOrBroadcast(targetGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelHitTarget_VALUE, msg);
    }

    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        if (guid <= 0 || effectId <= 0 || uniqueId <= 0) {
            return;
        }

        if (sightSystem != null && pos != null) {
            sightSystem.registerOrUpdateRangeModel(guid, effectId, uniqueId, dir, pos);
            return;
        }

        GSToGC.RangeEffect.Builder b = GSToGC.RangeEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId);

        if (dir != null) {
            int angle = BattleMath.calcAngleDeg(dir);
            b.setDir(GSToGC.Dir.newBuilder().setAngle(angle).build());
        }
        if (pos != null) {
            b.setPos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(pos.getX()))
                    .setZ((int) Math.round(pos.getZ()))
                    .build());
        }

        GSToGC.RangeEffect msg = b.build();
        if (sightSystem != null && session.getBattleUnicastOutboundInternal() != null && pos != null) {
            java.util.Set<Long> watchers = sightSystem.getWatchersForPosition(pos);
            if (!watchers.isEmpty()) {
                byte[] payload = msg.toByteArray();
                for (Long watcher : watchers) {
                    if (watcher == null || watcher <= 0) {
                        continue;
                    }
                    session.getBattleUnicastOutboundInternal().sendToUser(
                            watcher,
                            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE,
                            payload);
                }
                return;
            }
        }

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE, msg);
    }

    public long notifySkillModelRangeInSpecialSight(int specialGroup,
                                                    long guid,
                                                    int effectId,
                                                    int uniqueId,
                                                    Vector3 dir,
                                                    Position pos) {
        if (specialGroup <= 0 || guid <= 0 || effectId <= 0 || uniqueId <= 0 || pos == null || sightSystem == null) {
            return 0L;
        }
        return sightSystem.registerOrUpdateSpecialRangeModel(specialGroup, guid, effectId, uniqueId, dir, pos);
    }

    public void notifySkillModelRangeEndInSpecialSight(int specialGroup, long guid, int uniqueId) {
        if (specialGroup <= 0 || guid <= 0 || uniqueId <= 0 || sightSystem == null) {
            return;
        }
        sightSystem.unregisterSpecialRangeModel(specialGroup, guid, uniqueId);
    }

    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        if (guid <= 0 || uniqueId <= 0) {
            return;
        }

        if (sightSystem != null) {
            boolean removed = sightSystem.unregisterRangeModel(guid, uniqueId);
            if (removed) {
                return;
            }
        }

        GSToGC.RangeEffectEnd msg = GSToGC.RangeEffectEnd.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd)
                .setGuid(guid)
                .setUniqueid(uniqueId)
                .build();

        if (session.getBattleUnicastOutboundInternal() != null) {
            var playerToHero = session.getPlayerRegistry() != null ? session.getPlayerRegistry().getPlayerToHeroObjGuidMap() : null;
            if (playerToHero != null && !playerToHero.isEmpty()) {
                byte[] payload = msg.toByteArray();
                for (Long watcher : playerToHero.keySet()) {
                    if (watcher == null || watcher <= 0) {
                        continue;
                    }
                    session.getBattleUnicastOutboundInternal().sendToUser(
                            watcher,
                            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE,
                            payload);
                }
                return;
            }
        }

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE, msg);
    }

    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        notifySkillModelLeadingByAnchor(guid, guid, effectId, uniqueId, targetGuid, state);
    }

    public void notifySkillModelLeadingByAnchor(long anchorGuid,
                                                long guid,
                                                int effectId,
                                                int uniqueId,
                                                long targetGuid,
                                                int state) {
        if (anchorGuid <= 0 || guid <= 0 || effectId <= 0 || uniqueId <= 0) {
            return;
        }

        GSToGC.NotifySkillModelLeading.Builder b = GSToGC.NotifySkillModelLeading.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setState(state);
        if (targetGuid > 0) {
            b.setTarguid(targetGuid);
        }

        sendToVisibleOrBroadcast(anchorGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE, b.build());
    }

    public void notifySkillModelSummonEffect(long casterGuid, int effectId, long npcGuid) {
        if (casterGuid <= 0 || effectId <= 0 || npcGuid <= 0) {
            return;
        }

        GSToGC.SummonEffect msg = GSToGC.SummonEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setNpcguid(npcGuid)
                .build();

        sendToVisibleOrBroadcast(casterGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect_VALUE, msg);
    }

    public void notifySummonLifeTime(long anchorGuid,
                                     long npcGuid,
                                     int lifeTimeMs,
                                     int restTimeMs,
                                     Position pos,
                                     Vector3 dir) {
        if (npcGuid <= 0 || lifeTimeMs <= 0 || pos == null) {
            return;
        }

        int x = (int) Math.round(pos.getX());
        int z = (int) Math.round(pos.getZ());
        int angle = dir != null ? BattleMath.calcAngleDeg(dir) : 0;

        GSToGC.NotifySummonLifeTime msg = GSToGC.NotifySummonLifeTime.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime)
                .setGuid(npcGuid)
                .setLifetime(lifeTimeMs)
                .setResttime(Math.max(0, restTimeMs))
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

        long anchor = anchorGuid > 0 ? anchorGuid : npcGuid;
        sendToVisibleOrBroadcast(anchor, GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE, msg);
    }

    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        if (altarGuid <= 0 || objType <= 0) {
            return;
        }

        GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco)
                .setAltarid((int) Math.max(0L, Math.min(Integer.MAX_VALUE, altarGuid)))
                .setObjtype(Math.max(0, objType))
                .setOptype(Math.max(0, opType))
                .build();

        sendToVisibleOrBroadcast(altarGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE, msg);
    }

    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        if (altarGuid <= 0) {
            return;
        }

        GameUnit unit = session.getUnitRegistry().getUnit(altarGuid);
        if (!(unit instanceof NPC)) {
            return;
        }

        NPC npc = (NPC) unit;
        if (!npc.isAltarBuildingForIcon()) {
            return;
        }

        if (enabled) {
            if (objType <= 0 || ownerGuid <= 0) {
                return;
            }
            npc.setHoldNpcState(true, objType, ownerGuid);
            notifyAltarBSIco(altarGuid, objType, BattleSession.ALTAR_ICON_OP_ADD);
            return;
        }

        int typeToSend = objType > 0 ? objType : npc.getHoldNpcObjectType();
        npc.clearHoldNpcState();
        if (typeToSend > 0) {
            notifyAltarBSIco(altarGuid, typeToSend, BattleSession.ALTAR_ICON_OP_DEL);
        }
    }



    public long notifySkillModelStartLink(long guid,
                                          Position beginPos,
                                          long targetGuid,
                                          int effectId,
                                          int uniqueId,
                                          boolean useCasterPosAsStartPoint) {
        if (guid <= 0 || targetGuid <= 0 || effectId <= 0 || uniqueId <= 0) {
            return 0L;
        }

        if (sightSystem != null) {
            return sightSystem.registerOrUpdateLinkModel(guid,
                    beginPos,
                    targetGuid,
                    effectId,
                    uniqueId,
                    useCasterPosAsStartPoint);
        }

        GSToGC.NotifySkillModelStartLink.Builder b = GSToGC.NotifySkillModelStartLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setTargetguid(targetGuid);
        if (!useCasterPosAsStartPoint && beginPos != null) {
            b.setBeginpos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(beginPos.getX()))
                    .setZ((int) Math.round(beginPos.getZ()))
                    .build());
        }

        if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(
                    session.getBattleId(),
                    b.build(),
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE);
        }
        return 0L;
    }

    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        if (anchorGuid <= 0 || uniqueId <= 0) {
            return;
        }

        if (sightSystem != null) {
            boolean removed = sightSystem.unregisterLinkModel(anchorGuid, uniqueId);
            if (removed) {
                return;
            }
        }

        GSToGC.NotifySkillModelStopLink msg = GSToGC.NotifySkillModelStopLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink)
                .setUniqueid(uniqueId)
                .build();

        sendToVisibleOrBroadcast(anchorGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE, msg);
    }

    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        if (guid <= 0 || effectId <= 0) {
            return;
        }

        GSToGC.NotifySkillModelPurification.Builder b = GSToGC.NotifySkillModelPurification.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelPurification)
                .setGuid(guid)
                .setEffectid(effectId);
        if (targetGuid > 0) {
            b.setTargetguid(targetGuid);
        }

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelPurification_VALUE, b.build());
    }

    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        if (guid <= 0 || passiveSkillId <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.NotifyPassitiveSkillRelease msg = GSToGC.NotifyPassitiveSkillRelease.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillRelease)
                .setGuid(guid)
                .setSkillid(passiveSkillId)
                .setTimeLeft(Math.max(0, timeLeftMillis))
                .build();

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillRelease_VALUE, msg);
    }

    /**
     * 通知被动技能加载（对齐 C++ NotifyPassitiveSkillLoad）。
     * 当 {@code bIfHasStartEffect=true} 的被动被挂载时，向能看到施法者的 watcher 发送此通知。
     */
    public void notifyPassitiveSkillLoad(long guid, int passiveSkillId, long passiveUniqueid) {
        if (guid <= 0 || passiveSkillId <= 0 || passiveUniqueid <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.NotifyPassitiveSkillLoad msg = GSToGC.NotifyPassitiveSkillLoad.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad)
                .setGuid(guid)
                .setSkillid(passiveSkillId)
                .setUniqueid((int) passiveUniqueid)
                .build();

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE, msg);
    }

    /**
     * 通知被动技能卸载（对齐 C++ NotifyPassitiveSkillUnLoad）。
     * 当 {@code bIfHasStartEffect=true} 的被动被移除时，向能看到施法者的 watcher 发送此通知。
     */
    public void notifyPassitiveSkillUnLoad(long guid, int passiveSkillId, long passiveUniqueid) {
        if (guid <= 0 || passiveSkillId <= 0 || passiveUniqueid <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.NotifyPassitiveSkillUnLoad msg = GSToGC.NotifyPassitiveSkillUnLoad.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload)
                .setGuid(guid)
                .setSkillid(passiveSkillId)
                .setUniqueid((int) passiveUniqueid)
                .build();

        sendToVisibleOrBroadcast(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload_VALUE, msg);
    }

    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        if (targetGuid <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.CurCP msg = GSToGC.CurCP.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP)
                .setTargetguid(targetGuid)
                .setPersonCp(Math.max(0, personCp))
                .setTeamCp(Math.max(0, teamCp))
                .build();

        sendToHeroOwnerAndObservers(targetGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP_VALUE, msg);

    }

    public void notifyFuryValueChanged(long heroObjGuid) {
        if (heroObjGuid <= 0 || !hasOutbound()) {
            return;
        }

        GameUnit unit = session.getUnitRegistry().getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        sendToHeroOwnerAndObservers(
                heroObjGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE,
                buildFuryValueMessage(hero));
    }


    public void notifyFuryStateChanged(long heroObjGuid) {
        if (heroObjGuid <= 0 || !hasOutbound()) {
            return;
        }

        GameUnit unit = session.getUnitRegistry().getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        sendToVisibleOrBroadcast(
                heroObjGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE,
                buildFuryStateMessage(hero));
    }

    public void sendFuryValueSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.FuryVal msg = buildFuryValueMessage(hero);
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE,
                msg.toByteArray());
    }

    public void sendFuryStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.FuryState msg = buildFuryStateMessage(hero);
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE,
                msg.toByteArray());
    }

    public void sendSkillInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        for (GSToGC.NotifySkillInfo msg : buildSkillInfoMessages(hero)) {
            session.getBattleUnicastOutboundInternal().sendToUser(
                    watcherGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo_VALUE,
                    msg.toByteArray());
        }
    }

    public void notifySkillInfoChanged(long heroObjGuid) {
        if (heroObjGuid <= 0 || session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        GameUnit unit = session.getUnitRegistry().getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        for (GSToGC.NotifySkillInfo msg : buildSkillInfoMessages(hero)) {
            sendToHeroOwnerAndObservers(
                    heroObjGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo_VALUE,
                    msg);
        }
    }

    public void sendGoodsInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {

        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.NotifyGoodsInfo msg = buildGoodsInfoMessage(hero);
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE,
                msg.toByteArray());
    }

    public void sendAbsorbInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.AbsorbRes msg = buildAbsorbInfoMessage(hero);
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyAbsorbMonsterResult_VALUE,
                msg.toByteArray());
    }

    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {


        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.NotifyHeroInfo msg = buildHeroInfoMessage(hero);
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE,
                msg.toByteArray());
    }


    public void notifyHeroInfoChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = session.getUnitRegistry().getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        sendToVisibleOrBroadcast(
                heroObjGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE,
                buildHeroInfoMessage(hero));
    }

    public void notifyGoodsInfoChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = session.getUnitRegistry().getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        sendToHeroOwnerAndObservers(
                heroObjGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE,
                buildGoodsInfoMessage(hero));

    }


    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || unit == null) {
            return;
        }
        if (unit.isHero() || unit.getMasterGuid() <= 0) {
            return;
        }

        int lifeTimeMs = unit.getSummonTotalLifeTimeMs();
        if (lifeTimeMs <= 0) {
            return;
        }

        Position pos = unit.getPosition();
        if (pos == null) {
            return;
        }

        long snapshotNowMillis = nowMillis > 0 ? nowMillis : System.currentTimeMillis();
        int angle = BattleMath.calcAngleDeg(unit.getDirection());
        GSToGC.NotifySummonLifeTime msg = GSToGC.NotifySummonLifeTime.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime)
                .setGuid(unit.getObjectId())
                .setLifetime(lifeTimeMs)
                .setResttime(unit.getSummonRestLifeTimeMs(snapshotNowMillis))
                .setPos(GSToGC.Pos.newBuilder()
                        .setX((int) Math.round(pos.getX()))
                        .setZ((int) Math.round(pos.getZ()))
                        .build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE,
                msg.toByteArray());
    }

    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || session.getBattleUnicastOutboundInternal() == null || !(unit instanceof NPC)) {
            return;
        }

        NPC npc = (NPC) unit;
        if (!npc.isAltarBuildingForIcon() || !npc.hasHoldNpcState()) {
            return;
        }

        GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco)
                .setAltarid((int) Math.max(0L, Math.min(Integer.MAX_VALUE, npc.getObjectId())))
                .setObjtype(Math.max(0, npc.getHoldNpcObjectType()))
                .setOptype(BattleSession.ALTAR_ICON_OP_ADD)
                .build();

        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE,
                msg.toByteArray());
    }



    public void notifyBuffEffect(long casterGuid, long targetGuid, int effectId, int uniqueId, int remainMs, int state) {
        if (targetGuid <= 0 || effectId <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.BuffEffect msg = GSToGC.BuffEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setTarguid(targetGuid)
                .setTime(Math.max(0, remainMs))
                .setState(state)
                .build();

        sendToVisibleOrBroadcast(targetGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE, msg);
    }

    public void broadcastHpChange(long objGuid, int hp, GSToGC.HPMPChangeReason reason) {
        if (objGuid <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.HPChange msg = GSToGC.HPChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange)
                .setGuid(objGuid)
                .setHp(hp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.NormalHurt)
                .build();

        sendToVisibleOrBroadcast(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE, msg);
    }

    public void broadcastMpChange(long objGuid, int mp, GSToGC.HPMPChangeReason reason) {
        if (objGuid <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.MpChange msg = GSToGC.MpChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange)
                .setGuid(objGuid)
                .setMp(mp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume)
                .build();

        sendToVisibleOrBroadcast(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE, msg);
    }

    public void notifyBlastHurt(long objGuid, int blastHp) {
        if (objGuid <= 0 || blastHp <= 0 || !hasOutbound()) {
            return;
        }

        GSToGC.NotifyBlastHurt msg = GSToGC.NotifyBlastHurt.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt)
                .setGuid(objGuid)
                .setBlasthp(blastHp)
                .build();

        sendToVisibleOrBroadcast(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt_VALUE, msg);
    }

    public void notifyHeroRebornTimes(long userId, Hero hero, int remainTimes, boolean includeGold) {
        if (userId <= 0 || hero == null || session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        GSToGC.RebornTimes.Builder builder = GSToGC.RebornTimes.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroRebornTimes)
                .setMasterguid(hero.getObjectId())
                .setSendtimes(Math.max(0L, hero.getDeathTime()))
                .setRemainTimes(Math.max(0, remainTimes))
                .setRebornTime(Math.max(0, hero.getHeroRebornTimes()));
        if (includeGold) {
            builder.setGold(Math.max(0, hero.getBuyRebornCost()));
        }

        session.getBattleUnicastOutboundInternal().sendToUser(
                userId,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroRebornTimes_VALUE,
                builder.build().toByteArray());
    }

    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {

        if (objGuid <= 0 || objType <= 0 || bornPos == null) {
            return;
        }

        GSToGC.BornSoler msg = GSToGC.BornSoler.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBornSolder)
                .setType(objType)
                .setCamp(campId)
                .setPos(GSToGC.Pos.newBuilder()
                        .setX((int) Math.round(bornPos.getX()))
                        .setZ((int) Math.round(bornPos.getZ()))
                        .build())
                .setGuid(objGuid)
                .build();

        sendToVisibleOrBroadcast(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyBornSolder_VALUE, msg);
    }

    private GSToGC.NotifyHeroInfo buildHeroInfoMessage(Hero hero) {
        int exp = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, hero.getExperience()));
        return GSToGC.NotifyHeroInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo)
                .setGuid(hero.getObjectId())
                .setLevel(Math.max(0, hero.getLevel()))
                .setExp(exp)
                .setFury(hero.getHeroInfoFuryFlag())
                .setAbsorb1(Math.max(0, hero.getAbsorbMonsterTypeId(0)))

                .setAbsorb2(Math.max(0, hero.getAbsorbMonsterTypeId(1)))
                .build();
    }

    private GSToGC.FuryVal buildFuryValueMessage(Hero hero) {
        return GSToGC.FuryVal.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue)
                .setGuid(hero.getObjectId())
                .setFury(hero.getCurrentFuryValue())
                .build();
    }

    private GSToGC.FuryState buildFuryStateMessage(Hero hero) {
        return GSToGC.FuryState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState)
                .setGuid(hero.getObjectId())
                .setState(hero.getFuryState())
                .build();
    }

    private List<GSToGC.NotifySkillInfo> buildSkillInfoMessages(Hero hero) {
        int[] heroSkillList = UnitConfigManager.getInstance().getHeroSkillList(hero.getHeroTypeId());
        if (heroSkillList == null || heroSkillList.length == 0) {
            return Collections.emptyList();
        }

        List<GSToGC.NotifySkillInfo> messages = new ArrayList<>(heroSkillList.length);
        for (int slot = 0; slot < heroSkillList.length; slot++) {
            int sourceSkillId = Math.max(0, heroSkillList[slot]);
            int displaySkillId = resolveDisplayedSkillId(hero, heroSkillList, slot, sourceSkillId);
            if (displaySkillId <= 0) {
                continue;
            }

            messages.add(GSToGC.NotifySkillInfo.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo)
                    .setGuid(hero.getObjectId())
                    .setSkillslot(slot)
                    .setSkillid(displaySkillId)
                    .setTime(getSkillCooldownMillis(hero.getObjectId(), sourceSkillId))
                    .build());
        }
        return messages;
    }

    private int resolveDisplayedSkillId(Hero hero, int[] heroSkillList, int slot, int defaultSkillId) {
        if (!hero.isFuryRunState()) {
            return defaultSkillId;
        }
        if (slot == 0 && heroSkillList.length > 2 && heroSkillList[2] > 0) {
            return heroSkillList[2];
        }
        if (slot == 1 && heroSkillList.length > 3 && heroSkillList[3] > 0) {
            return heroSkillList[3];
        }
        return defaultSkillId;
    }

    private GSToGC.NotifyGoodsInfo buildGoodsInfoMessage(Hero hero) {
        GSToGC.NotifyGoodsInfo.Builder builder = GSToGC.NotifyGoodsInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf)
                .setGuid(hero.getObjectId());

        for (int pos = 0; pos < hero.getGoodsSlotSize(); pos++) {
            int goodsTypeId = hero.getGoodsTypeIdAt(pos);
            if (goodsTypeId <= 0 || !hero.hasGoodsAt(pos)) {
                continue;
            }

            int goodsSkillId = hero.getGoodsSkillIdAt(pos);
            builder.addInfo(GSToGC.NotifyGoodsInfo.GoodsInfo.newBuilder()
                    .setPos(pos)
                    .setTyepid(goodsTypeId)
                    .setNum(hero.getGoodsNotifyCountAt(pos))
                    .setIfComposed(hero.isGoodsComposedAt(pos))
                    .setState(hero.getGoodsStateAt(pos))
                    .setStatetime(getSkillCooldownMillis(hero.getObjectId(), goodsSkillId))
                    .build());
        }

        return builder.build();
    }


    private GSToGC.AbsorbRes buildAbsorbInfoMessage(Hero hero) {
        return GSToGC.AbsorbRes.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyAbsorbMonsterResult)
                .setGuid(hero.getObjectId())
                .setRes(true)
                .setAbsorb1(Math.max(0, hero.getAbsorbMonsterTypeId(0)))
                .setAbsorb2(Math.max(0, hero.getAbsorbMonsterTypeId(1)))
                .build();
    }

    private int getSkillCooldownMillis(long objGuid, int skillId) {
        if (objGuid <= 0 || skillId <= 0) {
            return 0;
        }
        SkillManager skillManager = session.getSkillManager(objGuid);
        if (skillManager == null) {
            return 0;
        }
        long remainMillis = Math.max(0L, skillManager.getSkillCooldown(skillId));
        return remainMillis > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) remainMillis;
    }

    private boolean hasOutbound() {

        return session.getBattleUnicastOutboundInternal() != null || session.getBattleOutboundInternal() != null;
    }


    private void sendToVisibleOrBroadcast(long anchorGuid, int otherMsgId, Message msg) {
        if (anchorGuid <= 0 || msg == null) {
            return;
        }
        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(anchorGuid, otherMsgId, msg);
            return;
        }
        if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, otherMsgId);
        }
    }

    /**
     * 对齐 C++ `SendMsgToSelfAndOB(...)`：英雄私有运行态只发给英雄本人和所有 OB watcher。
     */
    private void sendToHeroOwnerAndObservers(long heroObjGuid, int otherMsgId, Message msg) {
        if (heroObjGuid <= 0 || msg == null || session.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        LinkedHashSet<Long> recipients = new LinkedHashSet<>();
        long ownerPlayerGuid = resolveHeroOwnerPlayerGuid(heroObjGuid);
        if (ownerPlayerGuid > 0) {
            recipients.add(ownerPlayerGuid);
        }

        var playerRegistry = session.getPlayerRegistry();
        if (playerRegistry != null) {
            for (Long playerGuid : playerRegistry.getPlayerToHeroObjGuidMap().keySet()) {
                long resolvedGuid = playerGuid != null ? playerGuid : 0L;
                if (resolvedGuid <= 0 || resolvedGuid == ownerPlayerGuid) {
                    continue;
                }
                if (playerRegistry.isObserver(resolvedGuid)) {
                    recipients.add(resolvedGuid);
                }
            }
        }

        if (recipients.isEmpty()) {
            return;
        }

        byte[] payload = msg.toByteArray();
        for (Long recipient : recipients) {
            if (recipient == null || recipient <= 0) {
                continue;
            }
            session.getBattleUnicastOutboundInternal().sendToUser(recipient, otherMsgId, payload);
        }
    }

    private long resolveHeroOwnerPlayerGuid(long heroObjGuid) {
        var playerRegistry = session.getPlayerRegistry();
        if (playerRegistry != null) {
            Long playerGuid = playerRegistry.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
            if (playerGuid != null && playerGuid > 0) {
                return playerGuid;
            }
        }

        GameUnit unit = session.getUnitRegistry().getUnit(heroObjGuid);
        if (unit instanceof Hero hero && hero.getUserId() > 0) {
            return hero.getUserId();
        }
        return 0L;
    }

    // ==================== 被动技能 ChildSightObject 视野快照补发 ====================


    /**
     * 向指定 watcher 补发某个 unit 身上所有 hasStartEffect=true 的被动技能 Load 消息。
     * <p>
     * 对齐 C++ {@code CSSPassiveSkill::OnAppearInSight}：当新 watcher 进入 unit 视野时，
     * 需为该 unit 上的每个持久化 ChildSightObject（被动技能）发送 {@code NotifyPassitiveSkillLoad(82)}，
     * 确保迟到的 watcher 也能看到已存在的被动技能视觉效果。
     */
    public void sendPassiveSkillSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || unit == null || !hasOutbound()) {
            return;
        }
        var pm = session.getPassiveSkillManager();
        if (pm == null) {
            return;
        }
        var passives = pm.getActiveStartEffectPassivesForOwner(unit.getObjectId());
        if (passives.isEmpty()) {
            return;
        }
        for (var inst : passives) {
            GSToGC.NotifyPassitiveSkillLoad msg = GSToGC.NotifyPassitiveSkillLoad.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad)
                    .setGuid(unit.getObjectId())
                    .setSkillid(inst.getCfg().getPassiveSkillId())
                    .setUniqueid((int) inst.getUniqueId())
                    .build();
            session.getBattleUnicastOutboundInternal().sendToUser(
                    watcherGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE,
                    msg.toByteArray());
        }
    }

    /**
     * 向指定 watcher 补发某个 unit 身上所有 hasStartEffect=true 的被动技能 UnLoad 消息。
     * <p>
     * 对齐 C++ {@code CSSPassiveSkill::OnDisappearInSight}：当 unit 离开 watcher 视野时，
     * 需为该 unit 上的每个持久化 ChildSightObject 发送 {@code NotifyPassitiveSkillUnLoad(83)}。
     */
    public void sendPassiveSkillUnloadToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || unit == null || !hasOutbound()) {
            return;
        }
        var pm = session.getPassiveSkillManager();
        if (pm == null) {
            return;
        }
        var passives = pm.getActiveStartEffectPassivesForOwner(unit.getObjectId());
        if (passives.isEmpty()) {
            return;
        }
        for (var inst : passives) {
            GSToGC.NotifyPassitiveSkillUnLoad msg = GSToGC.NotifyPassitiveSkillUnLoad.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload)
                    .setGuid(unit.getObjectId())
                    .setSkillid(inst.getCfg().getPassiveSkillId())
                    .setUniqueid((int) inst.getUniqueId())
                    .build();
            session.getBattleUnicastOutboundInternal().sendToUser(
                    watcherGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload_VALUE,
                    msg.toByteArray());
        }
    }
}
