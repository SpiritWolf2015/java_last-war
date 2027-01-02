package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;

/**
 * 战斗协议通知服务。
 * <p>
 * 聚合 BattleSession 中的 notify* 下行协议构包与 AOI/广播路由，
 * BattleSession 仅保留 battle 线程边界和对外 facade。
 */
@BattleScope
public class BattleNotifyService implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService;

    private final HeroService heroService;

    private final GameObjectService gameObjectService;

    private final NpcAccess npcService;

    private final BattleMathService battleMathService;

    private final BattleOutboundGateway outbound;

    private final SightSystem sightSystem;

    private final UnitRegistry unitRegistry;

    private final UnitConfigLookup unitConfig;

    private final BattlePlayerLookup playerLookup;

    @Inject
    public BattleNotifyService(BattleOutboundGateway outbound,
        SightSystem sightSystem,
        UnitRegistry unitRegistry,
        UnitConfigLookup unitConfig,
                BattlePlayerLookup playerLookup, GameUnitQueryService gameUnitQueryService,
            HeroService heroService, GameObjectService gameObjectService, NpcAccess npcService,
            BattleMathService battleMathService) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.heroService = heroService;
        this.gameObjectService = gameObjectService;
        this.npcService = npcService;
        this.battleMathService = battleMathService;
        this.outbound = outbound;
        this.sightSystem = sightSystem;
        this.unitRegistry = unitRegistry;
        this.unitConfig = unitConfig;
        this.playerLookup = playerLookup;
    }

    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        if (guid <= 0 || effectId <= 0 || beginPos == null || dir == null) {
            return;
        }

        int x = (int) Math.round(beginPos.getX());
        int z = (int) Math.round(beginPos.getZ());
        int angle = battleMathService.calcAngleRadTimes10000(dir);

        GSToGC.NotifySkillModelStartForceMove msg = GSToGC.NotifySkillModelStartForceMove.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove)
            .setGuid(guid)
            .setEffectid(effectId)
            .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
            .setPod(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
            .setSpeed(speed)
            .build();

        // 对齐 C++ SSSkillEffect_Move.cpp: NotifyStartMoveToGC -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(guid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove_VALUE);
    }

    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        if (guid <= 0 || effectId <= 0 || pos == null) {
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

        // 对齐 C++ SSSkillEffect_Move.cpp: NotifyStopMoveToGC -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(guid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop_VALUE);
    }

    public void notifySkillModelStartForceMoveTeleport(long guid,
        int effectId,
        Position beginPos,
        Vector3 beginDir,
        Position tarPos) {
        if (guid <= 0 || effectId <= 0 || beginPos == null || tarPos == null) {
            return;
        }

        int bx = (int) Math.round(beginPos.getX());
        int bz = (int) Math.round(beginPos.getZ());
        int tx = (int) Math.round(tarPos.getX());
        int tz = (int) Math.round(tarPos.getZ());
        int angle = battleMathService.calcAngleRadTimes10000(beginDir);

        GSToGC.NotifySkillModelStartForceMoveTeleport msg = GSToGC.NotifySkillModelStartForceMoveTeleport.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport)
            .setGuid(guid)
            .setEffectid(effectId)
            .setBeginpos(GSToGC.Pos.newBuilder().setX(bx).setZ(bz).build())
            .setBegindir(GSToGC.Dir.newBuilder().setAngle(angle).build())
            .setTarpos(GSToGC.Pos.newBuilder().setX(tx).setZ(tz).build())
            .build();

        // 对齐 C++ SSSkillEffect_Move.cpp: NotifyMoveToGC -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(guid, msg,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport_VALUE);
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

        int angle = battleMathService.calcAngleRadTimes10000(dir);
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

        // 对齐 C++ SSSkillEffect_Fly.cpp: NotifyNewEmitObjectToGC -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(guid, b.build(), GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit_VALUE);
    }

    public void notifySkillModelEmitDestroy(long anchorGuid, int uniqueId) {
        if (anchorGuid <= 0 || uniqueId <= 0) {
            return;
        }

        GSToGC.DestroyEmitEffect msg = GSToGC.DestroyEmitEffect.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy)
            .setUniqueid(uniqueId)
            .build();

        // 对齐 C++ SSSkillEffect_Fly.cpp: NotifyDestroyIfNeeded -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(anchorGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy_VALUE);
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

        // 对齐 C++ SSSkillEffect_Fly.cpp: NotifyTurnEmitObjectToGC -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(guid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn_VALUE);
    }

    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        if (casterGuid <= 0 || effectId <= 0 || targetGuid <= 0) {
            return;
        }

        GSToGC.HitTar msg = GSToGC.HitTar.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelHitTarget)
            .setGuid(casterGuid)
            .setEffectid(effectId)
            .setTarguid(targetGuid)
            .build();

        // 对齐 C++ SendMsgToAllWatcher（按目标对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(targetGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelHitTarget_VALUE);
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
            int angle = battleMathService.calcAngleRadTimes10000(dir);
            b.setDir(GSToGC.Dir.newBuilder().setAngle(angle).build());
        }
        if (pos != null) {
            b.setPos(GSToGC.Pos.newBuilder()
                .setX((int) Math.round(pos.getX()))
                .setZ((int) Math.round(pos.getZ()))
                .build());
        }

        GSToGC.RangeEffect msg = b.build();
        if (sightSystem != null && outbound.getBattleUnicastOutboundInternal() != null && pos != null) {
            java.util.Set<Long> watchers = sightSystem.getWatchersForPosition(pos);
            if (!watchers.isEmpty()) {
                byte[] payload = msg.toByteArray();
                for (Long watcher : watchers) {
                    if (watcher == null || watcher <= 0) {
                        continue;
                    }
                    outbound.getBattleUnicastOutboundInternal().sendToUser(
                        watcher,
                        GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE,
                        payload);
                }
                return;
            }
        }

        // 对齐 C++ SendMsgToAllWatcher（按对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(guid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE);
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

        // 对齐 C++ SendMsgToAllWatcher（按对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(guid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE);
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

        // 对齐 C++ SSSkillEffect_Leading.cpp: NotifySkillModelLeadingToGC -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(anchorGuid, b.build(), GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE);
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

        // 对齐 C++ SSSkillEffect_Summon.cpp: NotifySummonEffectToGC -> GetBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(casterGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect_VALUE);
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
        int angle = dir != null ? battleMathService.calcAngleRadTimes10000(dir) : 0;

        GSToGC.NotifySummonLifeTime msg = GSToGC.NotifySummonLifeTime.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime)
            .setGuid(npcGuid)
            .setLifetime(lifeTimeMs)
            .setResttime(Math.max(0, restTimeMs))
            .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
            .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
            .build();

        // 对齐 C++ SendMsgToAllWatcher（按召唤物对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(npcGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE);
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

        // 对齐 C++ SSBattle_Func.cpp: SendAltarIco -> SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(altarGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE);
    }

    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        if (altarGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(altarGuid);
        if (!(unit instanceof NPC)) {
            return;
        }

        NPC npc = (NPC) unit;
        if (!npcService.isAltarBuildingForIcon(npc)) {
            return;
        }

        if (enabled) {
            if (objType <= 0 || ownerGuid <= 0) {
                return;
            }
            npcService.setHoldNpcState(npc, true, objType, ownerGuid);
            notifyAltarBSIco(altarGuid, objType, BattleSession.ALTAR_ICON_OP_ADD);
            return;
        }

        int typeToSend = objType > 0 ? objType : npc.getHoldNpcObjectType();
        gameUnitQueryService.getBehaviorAccess(npc).clearHoldNpcState(npc);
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

        // 对齐 C++ SendMsgToAllWatcher（广播给所有watcher）
        outbound.sendMsgToAllWatcher(b.build(), GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE);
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

        // 对齐 C++ SendMsgToAllWatcher（按锚点对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(anchorGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE);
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

        // 对齐 C++ SendMsgToAllWatcher（按对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(guid, b.build(), GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelPurification_VALUE);
    }

    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        if (guid <= 0 || passiveSkillId <= 0) {
            return;
        }

        GSToGC.NotifyPassitiveSkillRelease msg = GSToGC.NotifyPassitiveSkillRelease.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillRelease)
            .setGuid(guid)
            .setSkillid(passiveSkillId)
            .setTimeLeft(Math.max(0, timeLeftMillis))
            .build();

        // 对齐 C++ SSPassiveSkill.cpp: NotifyPassitiveSkillReleaseToGC -> GetCurBattle()->SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(guid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillRelease_VALUE);
    }

    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        if (targetGuid <= 0) {
            return;
        }

        GSToGC.CurCP msg = GSToGC.CurCP.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP)
            .setTargetguid(targetGuid)
            .setPersonCp(Math.max(0, personCp))
            .setTeamCp(Math.max(0, teamCp))
            .build();

        // 对齐 C++ SendMsgToSelfAndOB（发给英雄主人和OB watcher）
        sendToHeroOwnerAndObservers(targetGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP_VALUE, msg);
    }

    /**
     * 对齐 C++ CSSGameUnit::NotifyKillHeroMsgToGC（SSGameUnit.cpp:530-543）：
     * 英雄击杀英雄后 BroadMsgToGC(GSToGC::HeroKills)，guid 为击杀者英雄 objguid。
     */
    public void notifyHeroKills(long killerHeroObjGuid, int kills) {
        if (killerHeroObjGuid <= 0) {
            return;
        }

        GSToGC.HeroKills msg = GSToGC.HeroKills.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroKills)
            .setGuid(killerHeroObjGuid)
            .setKills(Math.max(0, kills))
            .build();

        // 对齐 C++ BroadMsgToGC：发给战斗内全部 watcher，不是 SendMsgToSelfAndOB
        outbound.sendMsgToAllWatcher(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroKills_VALUE);
    }

    /**
     * 对齐 C++ CSSHero 死亡时 CurDeadTimes 广播（SSHero.cpp:1982-1994）：
     * BroadMsgToGC(GSToGC::CurDeadTimes)，objguid 为死亡英雄、deadtimes 为累加后的死亡数。
     *
     * <p>ifAced / herostate / herotitle 属连杀与团灭状态机制（CheckIfAced / HeroKillState），
     * 本轮不下发，proto2 可选字段保持缺省。
     */
    public void notifyCurDeadTimes(long deadHeroObjGuid, int deadTimes, int killerCamp, int camp,
        long reasonHeroObjGuid) {
        if (deadHeroObjGuid <= 0) {
            return;
        }

        GSToGC.CurDeadTimes.Builder builder = GSToGC.CurDeadTimes.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyCurDeadTimes)
            .setObjguid(deadHeroObjGuid)
            .setDeadtimes(Math.max(0, deadTimes))
            .setKillerCamp(Math.max(0, killerCamp))
            .setCamp(Math.max(0, camp));
        if (reasonHeroObjGuid > 0) {
            builder.setReasonheroguid(reasonHeroObjGuid);
        }

        // 对齐 C++ BroadMsgToGC：发给战斗内全部 watcher
        outbound.sendMsgToAllWatcher(builder.build(), GSToGC.MsgID.eMsgToGCFromGS_NotifyCurDeadTimes_VALUE);
    }

    public void notifyFuryValueChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        // 对齐 C++ SendMsgToSelfAndOB（发给英雄主人和OB watcher）
        sendToHeroOwnerAndObservers(
            heroObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE,
            buildFuryValueMessage(hero));
    }

    /**
     * 对齐 C++ `CSSHero::SyncExpInfoToGC()`：通知经验变化
     * 使用 SendMsgToSelfAndOB 发送，只发给英雄主人和OB观众
     */
    public void notifyExpChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        // 对齐 C++ SendMsgToSelfAndOB（发给英雄主人和OB watcher）
        sendToHeroOwnerAndObservers(
            heroObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyExpInfo_VALUE,
            buildExpMessage(hero));
    }

    /**
     * 构建经验消息（对齐 C++ `GSToGC::Exp`）
     */
    private GSToGC.Exp buildExpMessage(Hero hero) {
        return GSToGC.Exp.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyExpInfo)
            .setGuid(hero.getObjectId())
            .setExp(Math.max(0, (int) hero.getExperience()))
            .build();
    }

    /**
     * 对齐 C++ `CSSHero::AddKillNPC()`：通知击杀NPC计数变化
     * 使用 SendMsgToSelfAndOB 发送，只发给英雄主人和OB观众
     */
    public void notifyKillNPCChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        // 对齐 C++ SendMsgToSelfAndOB（发给英雄主人和OB watcher）
        sendToHeroOwnerAndObservers(
            heroObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyKillNPC_VALUE,
            buildKillNPCMessage(hero));
    }

    /**
     * 构建击杀NPC计数消息（对齐 C++ `GSToGC::NotifyKillNPC`）
     */
    private GSToGC.NotifyKillNPC buildKillNPCMessage(Hero hero) {
        return GSToGC.NotifyKillNPC.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyKillNPC)
            .setGuid(hero.getObjectId())
            .setKillnum((int) Math.max(0, hero.getKillNPC()))
            .build();
    }

    /**
     * 对齐 C++ `CSSBattle::PostMsgToGC_NotifyHeroReborn()`：通知英雄复活
     * 使用 SendMsgToSelfAndOB 发送，只发给英雄主人和OB观众
     */
    public void notifyHeroReborn(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GSToGC.NotifyHeroReborn msg = GSToGC.NotifyHeroReborn.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn)
            .build();

        // 对齐 C++ SendMsgToSelfAndOB（发给英雄主人和OB watcher）
        sendToHeroOwnerAndObservers(heroObjGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn_VALUE, msg);
    }

    /**
     * 对齐 C++ 复活成功消息：通知购买复活成功
     * 使用 SendMsgToSelfAndOB 发送，只发给英雄主人和OB观众
     */
    public void notifyBuyRebornSuccess(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GSToGC.RebornSuccess msg = GSToGC.RebornSuccess.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess)
            .setGuid(heroObjGuid)
            .build();

        // 对齐 C++ SendMsgToSelfAndOB（发给英雄主人和OB watcher）
        sendToHeroOwnerAndObservers(heroObjGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess_VALUE, msg);
    }

    public void notifyFuryStateChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        // 对齐 C++ SendMsgToAllWatcher（按英雄对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(heroObjGuid,
            buildFuryStateMessage(hero),
            GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE);
    }

    public void sendFuryValueSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.FuryVal msg = buildFuryValueMessage(hero);
        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE,
            msg.toByteArray());
    }

    public void sendFuryStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.FuryState msg = buildFuryStateMessage(hero);
        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE,
            msg.toByteArray());
    }

    public void sendSkillInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        for (GSToGC.NotifySkillInfo msg : buildSkillInfoMessages(hero)) {
            outbound.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo_VALUE,
                msg.toByteArray());
        }
    }

    public void notifySkillInfoChanged(long heroObjGuid) {
        if (heroObjGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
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

        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.NotifyGoodsInfo msg = buildGoodsInfoMessage(hero);
        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE,
            msg.toByteArray());
    }

    public void sendAbsorbInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.AbsorbRes msg = buildAbsorbInfoMessage(hero);
        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyAbsorbMonsterResult_VALUE,
            msg.toByteArray());
    }

    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {

        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.NotifyHeroInfo msg = buildHeroInfoMessage(hero);
        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE,
            msg.toByteArray());
    }

    public void notifyHeroInfoChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        // 对齐 C++ SendMsgToAllWatcher（按英雄对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(heroObjGuid,
            buildHeroInfoMessage(hero),
            GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE);
    }

    public void notifyGoodsInfoChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        sendToHeroOwnerAndObservers(
            heroObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE,
            buildGoodsInfoMessage(hero));

    }

    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || unit == null) {
            return;
        }
        if (gameUnitQueryService.isHero(unit) || unit.getMasterGuid() <= 0) {
            return;
        }

        int lifeTimeMs = unit.getSummonTotalLifeTimeMs();
        if (lifeTimeMs <= 0) {
            return;
        }

        Position pos = gameObjectService.getPosition(unit);
        if (pos == null) {
            return;
        }

        long snapshotNowMillis = nowMillis > 0 ? nowMillis : System.currentTimeMillis();
        int angle = battleMathService.calcAngleRadTimes10000(gameObjectService.getDirection(unit));
        GSToGC.NotifySummonLifeTime msg = GSToGC.NotifySummonLifeTime.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime)
            .setGuid(unit.getObjectId())
            .setLifetime(lifeTimeMs)
            .setResttime(gameUnitQueryService.getSummonRestLifeTimeMs(unit, snapshotNowMillis))
            .setPos(GSToGC.Pos.newBuilder()
                .setX((int) Math.round(pos.getX()))
                .setZ((int) Math.round(pos.getZ()))
                .build())
            .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
            .build();

        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE,
            msg.toByteArray());
    }

    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || outbound.getBattleUnicastOutboundInternal() == null || !(unit instanceof NPC)) {
            return;
        }

        NPC npc = (NPC) unit;
        if (!npcService.isAltarBuildingForIcon(npc) || !npcService.hasHoldNpcState(npc)) {
            return;
        }

        GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco)
            .setAltarid((int) Math.max(0L, Math.min(Integer.MAX_VALUE, npc.getObjectId())))
            .setObjtype(Math.max(0, npc.getHoldNpcObjectType()))
            .setOptype(BattleSession.ALTAR_ICON_OP_ADD)
            .build();

        outbound.getBattleUnicastOutboundInternal().sendToUser(
            watcherGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE,
            msg.toByteArray());
    }

    public void broadcastHpChange(long objGuid, int hp, GSToGC.HPMPChangeReason reason) {
        if (objGuid <= 0) {
            return;
        }

        GSToGC.HPChange msg = GSToGC.HPChange.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange)
            .setGuid(objGuid)
            .setHp(hp)
            .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.NormalHurt)
            .build();

        // 对齐 C++ SSGUParameterMgr::SynHP -> SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE);
    }

    public void broadcastMpChange(long objGuid, int mp, GSToGC.HPMPChangeReason reason) {
        if (objGuid <= 0) {
            return;
        }

        GSToGC.MpChange msg = GSToGC.MpChange.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange)
            .setGuid(objGuid)
            .setMp(mp)
            .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume)
            .build();

        // 对齐 C++ SSGUParameterMgr::SynMP -> SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE);
    }

    public void notifyBlastHurt(long objGuid, int blastHp) {
        if (objGuid <= 0 || blastHp <= 0) {
            return;
        }

        GSToGC.NotifyBlastHurt msg = GSToGC.NotifyBlastHurt.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt)
            .setGuid(objGuid)
            .setBlasthp(blastHp)
            .build();

        // 对齐 C++ SendMsgToAllWatcher（按对象的可见watcher发送）
        outbound.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt_VALUE);
    }

    public void notifyHeroRebornTimes(long userId, Hero hero, int remainTimes, boolean includeGold) {
        if (userId <= 0 || hero == null || outbound.getBattleUnicastOutboundInternal() == null) {
            return;
        }

        GSToGC.RebornTimes.Builder builder = GSToGC.RebornTimes.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroRebornTimes)
            .setMasterguid(hero.getObjectId())
            .setSendtimes(Math.max(0L, hero.getDeathTime()))
            .setRemainTimes(Math.max(0, remainTimes))
            .setRebornTime(Math.max(0, hero.getHeroRebornTimes()));
        if (includeGold) {
            builder.setGold(Math.max(0, heroService.getBuyRebornCost(hero)));
        }

        outbound.getBattleUnicastOutboundInternal().sendToUser(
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

        // 对齐 C++ SSBattle_Func.cpp: SendMsgWhenAltarBornSolder -> SendMsgToAllWatcher
        outbound.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBornSolder_VALUE);
    }

    private GSToGC.NotifyHeroInfo buildHeroInfoMessage(Hero hero) {
        int exp = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, hero.getExperience()));
        return GSToGC.NotifyHeroInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo)
            .setGuid(hero.getObjectId())
            .setLevel(Math.max(0, hero.getLevel()))
            .setExp(exp)
            .setFury(heroService.getHeroInfoFuryFlag(hero))
            .setAbsorb1(Math.max(0, heroService.getAbsorbMonsterTypeId(hero, 0)))

            .setAbsorb2(Math.max(0, heroService.getAbsorbMonsterTypeId(hero, 1)))
            .build();
    }

    private GSToGC.FuryVal buildFuryValueMessage(Hero hero) {
        return GSToGC.FuryVal.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue)
            .setGuid(hero.getObjectId())
            .setFury(heroService.furyValueOf(hero))
            .build();
    }

    private GSToGC.FuryState buildFuryStateMessage(Hero hero) {
        return GSToGC.FuryState.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState)
            .setGuid(hero.getObjectId())
            .setState(heroService.getFuryState(hero))
            .build();
    }

    private List<GSToGC.NotifySkillInfo> buildSkillInfoMessages(Hero hero) {
        int[] heroSkillList = unitConfig.getHeroSkillList(hero.getHeroTypeId());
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
        if (!heroService.isFuryRunState(hero)) {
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

        for (int pos = 0; pos < heroService.getGoodsSlotSize(hero); pos++) {
            int goodsTypeId = heroService.getGoodsTypeIdAt(hero, pos);
            if (goodsTypeId <= 0 || !heroService.hasGoodsAt(hero, pos)) {
                continue;
            }

            int goodsSkillId = heroService.getGoodsSkillIdAt(hero, pos);
            builder.addInfo(GSToGC.NotifyGoodsInfo.GoodsInfo.newBuilder()
                .setPos(pos)
                .setTyepid(goodsTypeId)
                .setNum(heroService.getGoodsNotifyCountAt(hero, pos))
                .setIfComposed(heroService.isGoodsComposedAt(hero, pos))
                .setState(heroService.getGoodsStateAt(hero, pos))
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
            .setAbsorb1(Math.max(0, heroService.getAbsorbMonsterTypeId(hero, 0)))
            .setAbsorb2(Math.max(0, heroService.getAbsorbMonsterTypeId(hero, 1)))
            .build();
    }

    private int getSkillCooldownMillis(long objGuid, int skillId) {
        if (objGuid <= 0 || skillId <= 0) {
            return 0;
        }
        UnitSkillManagerAccess skillManager = unitRegistry.getSkillManager(objGuid);
        if (skillManager == null) {
            return 0;
        }
        long remainMillis = Math.max(0L, skillManager.getSkillCooldown(skillId));
        return remainMillis > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) remainMillis;
    }

    /**
     * 对齐 C++ {@code SendMsgToSelfAndOB(...)}：英雄私有运行态只发给英雄本人和所有 OB watcher。
     *
     * <p>实现：将消息构包后，通过 {@link BattleSession#sendMsgToSelfAndOB} 委托给
     * {@link SightSystem#sendMsgToSelfAndOB}，由视野系统统一完成“英雄主人 + OB 观众”的路由与发送，
     * 与 C++ {@code CSSBattle::SendMsgToSelfAndOB} 的调用链完全一致。
     */
    private void sendToHeroOwnerAndObservers(long heroObjGuid, int otherMsgId, Message msg) {
        if (heroObjGuid <= 0 || msg == null) {
            return;
        }

        long ownerPlayerGuid = resolveHeroOwnerPlayerGuid(heroObjGuid);
        if (ownerPlayerGuid <= 0) {
            return;
        }

        outbound.sendMsgToSelfAndOB(msg, otherMsgId, ownerPlayerGuid);
    }

    // ------------------------------------------------------------------------
    // 游戏提示广播（对齐 C++ `BroadTipsByType()`）
    // ------------------------------------------------------------------------

    /**
     * 广播游戏提示给所有 watcher（对齐 C++ `CSSBattle::BroadTipsByType()`）。
     *
     * <p>C++ 逻辑（见 SSBattle_Func.cpp:208-242）：
     * <ol>
     *   <li>检查是否为首次发送（通过 `m_mapTips` 去重）</li>
     *   <li>构造 `GSToGC::GameTips` 消息，设置 `campid` 和 `errocode` 字段</li>
     *   <li>调用 `SendMsgToAllWatcher(pMsg, pMsg.msgid())` 广播</li>
     * </ol>
     *
     * <p>支持的 tipsType（对齐 C++ `ETipsType` 枚举）：
     * <ul>
     *   <li>{@link #BattleSystemConsts.TIPS_SUPER_NPC_BORN} = eTips_SuperNPCBorn = 3（超级兵即将出发）</li>
     *   <li>{@link #BattleSystemConsts.TIPS_NPC_BORN} = eTips_NPCBorn = 2（小兵即将出发）</li>
     *   <li>{@link #BattleSystemConsts.TIPS_OBJ_APPEAR} = eTips_ObjAppear = 1（对象出现）</li>
     * </ul>
     *
     * @param tipsType 提示类型（对齐 C++ `ETipsType` 枚举值）
     */
    public void broadcastGameTips(int tipsType) {
        // 对齐 C++ `CSSBattle::BroadTipsByType()`（SSBattle_Func.cpp:208-242）
        GSToGC.GameTips msg = GSToGC.GameTips.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips)
            .setCampid(0)
            .setErrocode(tipsType)
            .build();
        outbound.sendMsgToAllWatcher(msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGuideTips_VALUE);
    }

    // ------------------------------------------------------------------------
    // 私有辅助方法
    // ------------------------------------------------------------------------

    private long resolveHeroOwnerPlayerGuid(long heroObjGuid) {
        if (playerLookup != null) {
            Long playerGuid = playerLookup.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
            if (playerGuid != null && playerGuid > 0) {
                return playerGuid;
            }
        }

        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (unit instanceof Hero hero && hero.getUserId() > 0) {
            return hero.getUserId();
        }
        return 0L;
    }

}
