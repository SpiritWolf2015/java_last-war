package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Set;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;

/**
 * 出站 / 通知能力承载者：把 {@link BattleNotifyGateway} 及其父接口 {@link BattleOutboundGateway}
 * 的全部实现体从 {@code BattleSession} 迁出，根对象只保留门面委托。
 *
 * <p>阶段 B 3.2：两个接口是继承关系且 38 个签名委托目标混合，故一次做完整个能力域，
 * 承载者 {@code implements BattleNotifyGateway} 由编译期保证签名与根对象同步。
 *
 * <p>承载者由 {@code BattleAssembler} 装配，委托到 {@code sightSystem} / {@code notifyService}
 * 等战斗级 service；这些 service 由装配器手工 new、不在编译期图里，故运行时循环引用
 * 不会被 Dagger 报环（与 design D8 / D10 一致）。
 *
 * <p>2 个出站 getter 返回构造时由 {@code BattleSeed} 提供的引用；根对象
 * {@code getBattleOutboundInternal()} / {@code getBattleUnicastOutboundInternal()} 仍返回
 * 自己的字段（大量测试经 setter 注入后取用），SHALL NOT 委托到本承载者。
 * 2 处自调用重载在本类内保持自调用，避免绕过潜在的子类覆写。
 */
public class BattleNotifyGatewayImpl implements BattleNotifyGateway, InBattleController {

    private final SightSystem sightSystem;

    private final BattleNotifyService notifyService;

    private final ActionStateSyncSystem actionStateSyncSystem;

    private final SkillStateSyncSystem skillStateSyncSystem;

    private final BattleUnitEventBridgeService unitEventBridgeService;

    private BattleOutbound battleOutbound;

    private BattleUnicastOutbound battleUnicastOutbound;

    /**
     * 由装配器注入本场战斗唯一的出站依赖。
     *
     * @param sightSystem 视野广播系统
     * @param notifyService 通知服务
     * @param actionStateSyncSystem 动作状态快照系统
     * @param skillStateSyncSystem 技能状态快照系统
     * @param unitEventBridgeService 单位事件桥接服务
     * @param battleOutbound 广播出口，可为 null
     * @param battleUnicastOutbound 单播出口，可为 null
     */
    public BattleNotifyGatewayImpl(SightSystem sightSystem, BattleNotifyService notifyService,
        ActionStateSyncSystem actionStateSyncSystem, SkillStateSyncSystem skillStateSyncSystem,
        BattleUnitEventBridgeService unitEventBridgeService, BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        this.sightSystem = sightSystem;
        this.notifyService = notifyService;
        this.actionStateSyncSystem = actionStateSyncSystem;
        this.skillStateSyncSystem = skillStateSyncSystem;
        this.unitEventBridgeService = unitEventBridgeService;
        this.battleOutbound = battleOutbound;
        this.battleUnicastOutbound = battleUnicastOutbound;
    }

    @Override
    public BattleOutbound getBattleOutboundInternal() {
        return battleOutbound;
    }

    @Override
    public BattleUnicastOutbound getBattleUnicastOutboundInternal() {
        return battleUnicastOutbound;
    }

    /** 运行期替换广播出口；由根对象 setter 转发，供装配后置与测试注入共用。 */
    public void setBattleOutbound(BattleOutbound battleOutbound) {
        this.battleOutbound = battleOutbound;
    }

    /** 运行期替换单播出口；由根对象 setter 转发，供装配后置与测试注入共用。 */
    public void setBattleUnicastOutbound(BattleUnicastOutbound battleUnicastOutbound) {
        this.battleUnicastOutbound = battleUnicastOutbound;
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
        sightSystem.sendMsgToAllWatcher(objGuid, msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        sightSystem.sendMsgToAllWatcher(msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        sightSystem.sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        sightSystem.sendMsgToAllWatcher(msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
        sightSystem.sendMsgToWatchers(msg, msgId, watcherGuids);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs) {
        sightSystem.sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId,
        Set<Long> watcherGuids, long delayTimeMs) {
        sightSystem.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        sightSystem.sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
    }

    @Override
    public void sendMsgToOB(Message msg, int msgId) {
        sightSystem.sendMsgToOB(msg, msgId);
    }

    @Override
    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyService.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        notifyService.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
    }

    @Override
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        actionStateSyncSystem.sendStateSnapshotToWatcher(watcherGuid, unit);
        skillStateSyncSystem.sendStateSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyService.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void notifyHeroInfoChanged(long heroObjGuid) {
        notifyService.notifyHeroInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        notifyService.notifyCurCp(targetGuid, personCp, teamCp);
    }

    @Override
    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        notifyService.notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
    }

    @Override
    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        notifyService.notifyAltarBSIco(altarGuid, objType, opType);
    }

    @Override
    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {
        notifyService.notifyBornSoler(objGuid, objType, campId, bornPos);
    }

    @Override
    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir,
        int speed) {
        notifyService.notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
    }

    @Override
    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        notifyService.notifySkillModelStartForceMoveStop(guid, effectId, pos);
    }

    @Override
    public void notifySkillModelStartForceMoveTeleport(long guid, int effectId, Position beginPos,
        Vector3 beginDir, Position tarPos) {
        notifyService.notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir, tarPos);
    }

    @Override
    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        notifyService.notifySkillModelRange(guid, effectId, uniqueId, dir, pos);
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId) {
        notifySkillModelRangeEnd(guid, uniqueId, null);
    }

    @Override
    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        notifyService.notifySkillModelRangeEnd(guid, uniqueId, pos);
    }

    @Override
    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        notifyService.notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
    }

    @Override
    public void notifySummonLifeTime(long anchorGuid, long npcGuid, int lifeTimeMs, int restTimeMs,
        Position pos, Vector3 dir) {
        notifyService.notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId,
        int uniqueId, boolean useCasterPosAsStartPoint) {
        return notifyService.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
            useCasterPosAsStartPoint);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId,
        int uniqueId) {
        return notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
            /*useCasterPosAsStartPoint=*/true);
    }

    @Override
    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        notifyService.notifySkillModelPurification(guid, targetGuid, effectId);
    }

    @Override
    public void notifySkillInfoChanged(long heroObjGuid) {
        notifyService.notifySkillInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyBlastHurt(long objGuid, int blastHp) {
        notifyService.notifyBlastHurt(objGuid, blastHp);
    }

    @Override
    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        notifyService.notifySkillModelStopLink(anchorGuid, uniqueId);
    }

    @Override
    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        notifyService.notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
    }

    @Override
    public BattleNotifyService getNotifyService() {
        return notifyService;
    }

    @Override
    public void notifyFuryStateChanged(long heroObjGuid) {
        notifyService.notifyFuryStateChanged(heroObjGuid);
    }

    @Override
    public GameUnitListener createUnitBroadcastListener(long objGuid) {
        return unitEventBridgeService.createListener(objGuid);
    }
}
