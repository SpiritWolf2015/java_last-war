package com.gzc.just.play.last.war.sceneserver.sight.notify;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.sight.object.LinkSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;


import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;

/**
 * 视野通知服务：承接 Unit / Range / Link 进入/离开视野时的协议拼装与发送，
 * 让对象出口与 `SightSystem` 共用同一套通知实现。
 */
public final class SightNotifyService {

    private final BattleSession session;

    public SightNotifyService(BattleSession session) {
        this.session = Objects.requireNonNull(session, "session");
    }

    public void sendUnitAppear(long watcherGuid, GameUnit unit, long nowMillis, boolean includeSummonLifeSnapshot) {
        if (unit == null) {
            return;
        }
        ArrayList<GameUnit> single = new ArrayList<>(1);
        single.add(unit);
        sendUnitsAppear(watcherGuid, single, nowMillis, includeSummonLifeSnapshot);
    }

    public void sendUnitDisappear(long watcherGuid, GameUnit unit, long nowMillis) {
        if (unit == null) {
            return;
        }
        ArrayList<GameUnit> single = new ArrayList<>(1);
        single.add(unit);
        sendUnitsDisappear(watcherGuid, single, nowMillis);
    }

    public void sendUnitsAppear(long watcherGuid,
                                Collection<GameUnit> units,
                                long nowMillis,
                                boolean includeSummonLifeSnapshot) {
        if (!canSendToWatcher(watcherGuid) || units == null || units.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> validUnits = new ArrayList<>();
        GSToGC.GOAppear.Builder builder = GSToGC.GOAppear.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

        for (GameUnit unit : units) {
            if (unit == null || unit.getObjectId() <= 0) {
                continue;
            }
            validUnits.add(unit);
            builder.addInfo(buildAppearInfo(unit));
        }

        GSToGC.GOAppear msg = builder.build();
        if (msg.getInfoCount() <= 0) {
            return;
        }

        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE,
                msg.toByteArray());

        for (GameUnit unit : validUnits) {
            session.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
        }
        if (includeSummonLifeSnapshot) {
            for (GameUnit unit : validUnits) {
                session.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
            }
        }
        for (GameUnit unit : validUnits) {
            session.sendStateSnapshotToWatcher(watcherGuid, unit);
        }
        for (GameUnit unit : validUnits) {
            session.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
        }
        for (GameUnit unit : validUnits) {
            session.getSightSystem().notifyBoundChildAppearForWatcher(watcherGuid, unit.getObjectId());
        }

    }

    public void sendUnitsDisappear(long watcherGuid, Collection<GameUnit> units, long nowMillis) {
        if (!canSendToWatcher(watcherGuid) || units == null || units.isEmpty()) {
            return;
        }

        ArrayList<GameUnit> validUnits = new ArrayList<>();
        ArrayList<Long> objGuids = new ArrayList<>();
        for (GameUnit unit : units) {
            if (unit == null || unit.getObjectId() <= 0) {
                continue;
            }
            validUnits.add(unit);
            objGuids.add(unit.getObjectId());
        }
        if (objGuids.isEmpty()) {
            return;
        }

        for (GameUnit unit : validUnits) {
            session.getSightSystem().notifyBoundChildDisappearForWatcher(watcherGuid, unit.getObjectId());
        }
        sendDisappearInfo(watcherGuid, objGuids);

    }

    public void sendDisappearInfo(long watcherGuid, Collection<Long> objGuids) {
        if (!canSendToWatcher(watcherGuid) || objGuids == null || objGuids.isEmpty()) {
            return;
        }

        GSToGC.DisappearInfo.Builder builder = GSToGC.DisappearInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear);
        for (Long objGuid : objGuids) {
            if (objGuid != null && objGuid > 0) {
                builder.addGuid(objGuid);
            }
        }

        GSToGC.DisappearInfo msg = builder.build();
        if (msg.getGuidCount() <= 0) {
            return;
        }

        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE,
                msg.toByteArray());
    }

    public void sendRangeAppear(long watcherGuid, RangeSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        GSToGC.RangeEffect msg = buildRangeMsg(sightObject);
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE,
                msg.toByteArray());
    }

    public void sendRangeDisappear(long watcherGuid, RangeSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        GSToGC.RangeEffectEnd msg = buildRangeEndMsg(sightObject.getCasterGuid(), sightObject.getUniqueId());
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE,
                msg.toByteArray());
    }

    public void sendLinkAppear(long watcherGuid, LinkSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        GSToGC.NotifySkillModelStartLink msg = buildLinkStartMsg(sightObject);
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE,
                msg.toByteArray());
    }

    public void sendLinkDisappear(long watcherGuid, LinkSightObject sightObject) {
        if (!canSendToWatcher(watcherGuid) || sightObject == null) {
            return;
        }
        GSToGC.NotifySkillModelStopLink msg = buildLinkStopMsg(sightObject.getUniqueId());
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE,
                msg.toByteArray());
    }

    public void sendBuffAppear(long watcherGuid, BuffInstance buff, long nowMillis) {
        if (!canSendToWatcher(watcherGuid) || buff == null) {
            return;
        }
        GSToGC.BuffEffect msg = buildBuffMsg(buff, nowMillis, 0);
        if (msg == null) {
            return;
        }
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE,
                msg.toByteArray());
    }

    public void sendBuffDisappear(long watcherGuid, BuffInstance buff) {
        if (!canSendToWatcher(watcherGuid) || buff == null) {
            return;
        }
        GSToGC.BuffEffect msg = buildBuffMsg(buff, 0L, 1);
        if (msg == null) {
            return;
        }
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE,
                msg.toByteArray());
    }

    public void sendPassiveAppear(long watcherGuid, PassiveSkillInstance passive) {
        if (!canSendToWatcher(watcherGuid) || passive == null) {
            return;
        }
        GSToGC.NotifyPassitiveSkillLoad msg = buildPassiveLoadMsg(passive);
        if (msg == null) {
            return;
        }
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE,
                msg.toByteArray());
    }

    public void sendPassiveDisappear(long watcherGuid, PassiveSkillInstance passive) {
        if (!canSendToWatcher(watcherGuid) || passive == null) {
            return;
        }
        GSToGC.NotifyPassitiveSkillUnLoad msg = buildPassiveUnloadMsg(passive);
        if (msg == null) {
            return;
        }
        session.getBattleUnicastOutboundInternal().sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload_VALUE,
                msg.toByteArray());
    }

    private boolean canSendToWatcher(long watcherGuid) {
        return watcherGuid > 0 && session.getBattleUnicastOutboundInternal() != null;
    }


    private GSToGC.GOAppear.AppearInfo buildAppearInfo(GameUnit unit) {
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = BattleMath.calcAngleDeg(unit.getDirection());

        GSToGC.ObjType objType = unit.isHero() ? GSToGC.ObjType.ObjType_Hero : GSToGC.ObjType.ObjType_NPC;
        int objTypeId = 0;
        if (unit instanceof Hero) {
            objTypeId = ((Hero) unit).getHeroTypeId();
        } else if (unit instanceof NPC) {
            objTypeId = ((NPC) unit).getNpcTypeId();
        }

        return GSToGC.GOAppear.AppearInfo.newBuilder()
                .setMasterguid(unit.getMasterGuid())
                .setObjguid(unit.getObjectId())
                .setCamp(unit.getCamp() != null ? unit.getCamp().getCode() : 0)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setHp(Math.max(0, unit.getCurrentHealth()))
                .setMp(Math.max(0, unit.getCurrentMana()))
                .setObjType(objType)
                .setObjTypeId(objTypeId)
                .build();
    }

    private GSToGC.RangeEffect buildRangeMsg(RangeSightObject sightObject) {
        GSToGC.RangeEffect.Builder builder = GSToGC.RangeEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange)
                .setGuid(sightObject.getCasterGuid())
                .setEffectid(sightObject.getEffectId())
                .setUniqueid(sightObject.getUniqueId());

        if (sightObject.getDir() != null) {
            int angle = BattleMath.calcAngleDeg(sightObject.getDir());
            builder.setDir(GSToGC.Dir.newBuilder().setAngle(angle).build());
        }
        if (sightObject.getPos() != null) {
            builder.setPos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(sightObject.getPos().getX()))
                    .setZ((int) Math.round(sightObject.getPos().getZ()))
                    .build());
        }
        return builder.build();
    }

    private GSToGC.RangeEffectEnd buildRangeEndMsg(long casterGuid, int uniqueId) {
        return GSToGC.RangeEffectEnd.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd)
                .setGuid(casterGuid)
                .setUniqueid(uniqueId)
                .build();
    }

    private GSToGC.NotifySkillModelStartLink buildLinkStartMsg(LinkSightObject sightObject) {
        GSToGC.NotifySkillModelStartLink.Builder builder = GSToGC.NotifySkillModelStartLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink)
                .setEffectid(sightObject.getEffectId())
                .setUniqueid(sightObject.getUniqueId())
                .setTargetguid(sightObject.getTargetGuid());

        if (sightObject.isUseCasterPosAsStartPoint()) {
            builder.setGuid(sightObject.getCasterGuid());
        } else if (sightObject.getBeginPos() != null) {
            builder.setBeginpos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(sightObject.getBeginPos().getX()))
                    .setZ((int) Math.round(sightObject.getBeginPos().getZ()))
                    .build());
        } else {
            builder.setGuid(sightObject.getCasterGuid());
        }
        return builder.build();
    }

    private GSToGC.NotifySkillModelStopLink buildLinkStopMsg(int uniqueId) {
        return GSToGC.NotifySkillModelStopLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink)
                .setUniqueid(uniqueId)
                .build();
    }

    private GSToGC.BuffEffect buildBuffMsg(BuffInstance buff, long nowMillis, int state) {
        if (buff == null || buff.getEffectConfig() == null || buff.getTarget() == null) {
            return null;
        }
        int effectId = buff.getEffectConfig().getEffectId();
        if (effectId <= 0) {
            return null;
        }

        long casterGuid = buff.getCaster() != null ? buff.getCaster().getObjectId() : 0L;
        int remainMs = (state == 0) ? buff.getRemainingTimeMsInt(nowMillis) : 0;
        return GSToGC.BuffEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setUniqueid(buff.getBuffId())
                .setTarguid(buff.getTarget().getObjectId())
                .setTime(Math.max(0, remainMs))
                .setState(state)
                .build();
    }

    private GSToGC.NotifyPassitiveSkillLoad buildPassiveLoadMsg(PassiveSkillInstance passive) {
        if (passive == null || passive.getOwner() == null || passive.getUniqueId() <= 0) {
            return null;
        }
        PassiveSkillConfig cfg = passive.getCfg();
        if (cfg == null || !cfg.isHasStartEffect() || cfg.getPassiveSkillId() <= 0) {
            return null;
        }
        return GSToGC.NotifyPassitiveSkillLoad.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad)
                .setGuid(passive.getOwner().getObjectId())
                .setSkillid(cfg.getPassiveSkillId())
                .setUniqueid((int) passive.getUniqueId())
                .build();
    }

    private GSToGC.NotifyPassitiveSkillUnLoad buildPassiveUnloadMsg(PassiveSkillInstance passive) {
        if (passive == null || passive.getOwner() == null || passive.getUniqueId() <= 0) {
            return null;
        }
        PassiveSkillConfig cfg = passive.getCfg();
        if (cfg == null || !cfg.isHasStartEffect() || cfg.getPassiveSkillId() <= 0) {
            return null;
        }
        return GSToGC.NotifyPassitiveSkillUnLoad.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload)
                .setGuid(passive.getOwner().getObjectId())
                .setSkillid(cfg.getPassiveSkillId())
                .setUniqueid((int) passive.getUniqueId())
                .build();
    }
}

