package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Set;
import javax.inject.Inject;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;

/**
 * 出站 / 通知能力早构造句柄。
 *
 * <p>早构造、不依赖战斗根对象；装配末尾由 BattleAssembler 经 bindNotifyGateway 注入
 * 实际承载者，运行期把能力方法委托给该承载者，供单位对象图按能力域注入。
 */
@BattleScope
public class BattleNotifyGatewayHandle implements BattleNotifyGateway, BattleOutboundGateway, InBattleService {
    @Inject
    public BattleNotifyGatewayHandle() {
    }

    /** 装配末尾注入的本场通知承载者。 */
    private BattleNotifyGateway notifyGateway;

    /** 注入本场通知承载者；由 BattleAssembler 在承载者构造完成后调用。 */
    public void bindNotifyGateway(BattleNotifyGateway notifyGateway) {
        this.notifyGateway = notifyGateway;
    }

    @Override
    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        notifyGateway.notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
    }

    @Override
    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        notifyGateway.notifySkillModelStartForceMoveStop(guid, effectId, pos);
    }

    @Override
    public void notifySkillModelStartForceMoveTeleport(long guid,
        int effectId,
        Position beginPos,
        Vector3 beginDir,
        Position tarPos) {
        notifyGateway.notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir, tarPos);
    }

    @Override
    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        notifyGateway.notifySkillModelRange(guid, effectId, uniqueId, dir, pos);
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId) {
        notifyGateway.notifySkillModelRangeEnd(guid, uniqueId);
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        notifyGateway.notifySkillModelRangeEnd(guid, uniqueId, pos);
    }

    @Override
    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        notifyGateway.notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
    }

    @Override
    public void notifySummonLifeTime(long anchorGuid,
        long npcGuid,
        int lifeTimeMs,
        int restTimeMs,
        Position pos,
        Vector3 dir) {
        notifyGateway.notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
    }

    @Override
    public long notifySkillModelStartLink(long guid,
        Position beginPos,
        long targetGuid,
        int effectId,
        int uniqueId,
        boolean useCasterPosAsStartPoint) {
        return notifyGateway.notifySkillModelStartLink(guid,
            beginPos,
            targetGuid,
            effectId,
            uniqueId,
            useCasterPosAsStartPoint);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId) {
        return notifyGateway.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId);
    }

    @Override
    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        notifyGateway.notifySkillModelPurification(guid, targetGuid, effectId);
    }

    @Override
    public void notifySkillInfoChanged(long heroObjGuid) {
        notifyGateway.notifySkillInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyBlastHurt(long objGuid, int blastHp) {
        notifyGateway.notifyBlastHurt(objGuid, blastHp);
    }

    @Override
    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        notifyGateway.notifySkillModelStopLink(anchorGuid, uniqueId);
    }

    @Override
    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        notifyGateway.notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
    }

    @Override
    public BattleNotifyService getNotifyService() {
        return notifyGateway.getNotifyService();
    }

    @Override
    public void notifyFuryStateChanged(long heroObjGuid) {
        notifyGateway.notifyFuryStateChanged(heroObjGuid);
    }

    @Override
    public GameUnitListener createUnitBroadcastListener(long objGuid) {
        return notifyGateway.createUnitBroadcastListener(objGuid);
    }

    @Override
    public BattleOutbound getBattleOutboundInternal() {
        return notifyGateway.getBattleOutboundInternal();
    }

    @Override
    public BattleUnicastOutbound getBattleUnicastOutboundInternal() {
        return notifyGateway.getBattleUnicastOutboundInternal();
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
        notifyGateway.sendMsgToAllWatcher(objGuid, msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        notifyGateway.sendMsgToAllWatcher(msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        notifyGateway.sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        notifyGateway.sendMsgToAllWatcher(msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
        notifyGateway.sendMsgToWatchers(msg, msgId, watcherGuids);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs) {
        notifyGateway.sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchersByType(SightMsgType sightType,
        Message msg,
        int msgId,
        Set<Long> watcherGuids,
        long delayTimeMs) {
        notifyGateway.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        notifyGateway.sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
    }

    @Override
    public void sendMsgToOB(Message msg, int msgId) {
        notifyGateway.sendMsgToOB(msg, msgId);
    }

    @Override
    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyGateway.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        notifyGateway.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
    }

    @Override
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyGateway.sendStateSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyGateway.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void notifyHeroInfoChanged(long heroObjGuid) {
        notifyGateway.notifyHeroInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        notifyGateway.notifyCurCp(targetGuid, personCp, teamCp);
    }

    @Override
    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        notifyGateway.notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
    }

    @Override
    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        notifyGateway.notifyAltarBSIco(altarGuid, objType, opType);
    }

    @Override
    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {
        notifyGateway.notifyBornSoler(objGuid, objType, campId, bornPos);
    }
}
