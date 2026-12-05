package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Set;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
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
 * <p>早构造、只依赖战斗根对象；运行期把能力方法委托回根对象，供单位对象图按能力域注入。
 */
public class BattleNotifyGatewayHandle implements BattleNotifyGateway, BattleOutboundGateway, InBattleService {

    private final BattleSession session;

    public BattleNotifyGatewayHandle(BattleSession session) {
        this.session = session;
    }

    @Override
    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        session.getNotifyGateway().notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
    }

    @Override
    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        session.getNotifyGateway().notifySkillModelStartForceMoveStop(guid, effectId, pos);
    }

    @Override
    public void notifySkillModelStartForceMoveTeleport(long guid,
        int effectId,
        Position beginPos,
        Vector3 beginDir,
        Position tarPos) {
        session.getNotifyGateway().notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir, tarPos);
    }

    @Override
    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        session.notifySkillModelRange(guid, effectId, uniqueId, dir, pos);
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId) {
        session.notifySkillModelRangeEnd(guid, uniqueId);
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        session.notifySkillModelRangeEnd(guid, uniqueId, pos);
    }

    @Override
    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        session.getNotifyGateway().notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
    }

    @Override
    public void notifySummonLifeTime(long anchorGuid,
        long npcGuid,
        int lifeTimeMs,
        int restTimeMs,
        Position pos,
        Vector3 dir) {
        session.getNotifyGateway().notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
    }

    @Override
    public long notifySkillModelStartLink(long guid,
        Position beginPos,
        long targetGuid,
        int effectId,
        int uniqueId,
        boolean useCasterPosAsStartPoint) {
        return session.getNotifyGateway().notifySkillModelStartLink(guid,
            beginPos,
            targetGuid,
            effectId,
            uniqueId,
            useCasterPosAsStartPoint);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId) {
        return session.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId);
    }

    @Override
    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        session.getNotifyGateway().notifySkillModelPurification(guid, targetGuid, effectId);
    }

    @Override
    public void notifySkillInfoChanged(long heroObjGuid) {
        session.notifySkillInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyBlastHurt(long objGuid, int blastHp) {
        session.getNotifyGateway().notifyBlastHurt(objGuid, blastHp);
    }

    @Override
    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        session.getNotifyGateway().notifySkillModelStopLink(anchorGuid, uniqueId);
    }

    @Override
    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        session.getNotifyGateway().notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
    }

    @Override
    public BattleNotifyService getNotifyService() {
        return session.getNotifyGateway().getNotifyService();
    }

    @Override
    public void notifyFuryStateChanged(long heroObjGuid) {
        session.getNotifyGateway().notifyFuryStateChanged(heroObjGuid);
    }

    @Override
    public GameUnitListener createUnitBroadcastListener(long objGuid) {
        return session.getNotifyGateway().createUnitBroadcastListener(objGuid);
    }

    @Override
    public BattleOutbound getBattleOutboundInternal() {
        return session.getBattleOutboundInternal();
    }

    @Override
    public BattleUnicastOutbound getBattleUnicastOutboundInternal() {
        return session.getBattleUnicastOutboundInternal();
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
        session.getNotifyGateway().sendMsgToAllWatcher(objGuid, msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        session.getNotifyGateway().sendMsgToAllWatcher(msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        session.getNotifyGateway().sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        session.getNotifyGateway().sendMsgToAllWatcher(msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
        session.getNotifyGateway().sendMsgToWatchers(msg, msgId, watcherGuids);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs) {
        session.getNotifyGateway().sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchersByType(SightMsgType sightType,
        Message msg,
        int msgId,
        Set<Long> watcherGuids,
        long delayTimeMs) {
        session.getNotifyGateway().sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        session.getNotifyGateway().sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
    }

    @Override
    public void sendMsgToOB(Message msg, int msgId) {
        session.getNotifyGateway().sendMsgToOB(msg, msgId);
    }

    @Override
    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.getNotifyGateway().sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        session.getNotifyGateway().sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
    }

    @Override
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.getNotifyGateway().sendStateSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.getNotifyGateway().sendAltarIconSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void notifyHeroInfoChanged(long heroObjGuid) {
        session.getNotifyGateway().notifyHeroInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        session.notifyCurCp(targetGuid, personCp, teamCp);
    }

    @Override
    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        session.notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
    }

    @Override
    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        session.getNotifyGateway().notifyAltarBSIco(altarGuid, objType, opType);
    }

    @Override
    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {
        session.getNotifyGateway().notifyBornSoler(objGuid, objType, campId, bornPos);
    }
}
