package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * 剩余能力门面：把 7 个「零实现者 / 顺序受限」窄接口的实现统一收口为对战斗根对象的单行委托。
 *
 * <p>阶段 C 4.0 批 1（design D23 方案 A）。本类仅持有 {@link BattleContextView} 聚合契约视图
 * （构造器接收 {@link BattleSession}，运行时即根对象），无其它运行态字段；所有方法逐字委托回
 * 该视图，保持门禁、覆写与自调用重载语义不变。由 {@code BattleAssembler} 装配、不入编译期
 * Dagger 图。
 */
public class BattleResidualCapabilityFacade implements BattleEffectChainAccess,
    BattleUnitSpaceLookup, BattlePlayerIntentLookup, BattleGuideAccess,
    BattleLifecycleAccess, BattleNotifyGateway, BattleMessageGateway, InBattleController {

    /** 委托目标：本场战斗根对象的聚合契约视图（静态类型收窄，运行时即根对象）。 */
    private final BattleContextView session;

    public BattleResidualCapabilityFacade(BattleSession session) {
        this.session = session;
    }

    @Override
    public PassiveSkillManager getPassiveSkillManager() {
        return session.getPassiveSkillManager();
    }

    @Override
    public SightSystem getSightSystem() {
        return session.getSightSystem();
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis) {
        session.addEffect(effect, nowMillis);
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        session.addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit) {
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill) {
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir) {
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill,
            chainPos, chainDir);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis) {
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis);
    }

    @Override
    public BattleUnitFactory getUnitFactory() {
        return session.getUnitFactory();
    }

    @Override
    public BattleAiFactory getAiFactory() {
        return session.getAiFactory();
    }

    @Override
    public BattleEffectFactory getEffectFactory() {
        return session.getEffectFactory();
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic,
        int maxRadiusCells) {
        return session.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return session.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public double[] resetPosByPath(long moverObjGuid, double startX, double startZ, double endX, double endZ,
        boolean checkStatic, boolean checkDynamic) {
        return session.resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic, checkDynamic);
    }

    @Override
    public Position getFirstFreePosByPath(Position start, Position end, long ignoreObjGuid,
        boolean checkStatic, boolean checkDynamic) {
        return session.getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public boolean registerUnit(GameUnit unit) {
        return session.registerUnit(unit);
    }

    @Override
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        return session.checkObjCanBeHurt(beHurtObj, atkObj);
    }

    @Override
    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return session.resolveMasterAsHeroForEffects(master);
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        session.updateHeroPos(heroObjGuid, x, z, angle);
    }

    @Override
    public BattleMapNpcManager getMapNpcManager() {
        return session.getMapNpcManager();
    }

    @Override
    public GridNavMap getNavMap() {
        return session.getNavMap();
    }

    @Override
    public void setNavMap(GridNavMap navMap) {
        session.setNavMap(navMap);
    }

    @Override
    public long nextStaticNpcObjGuid(int objIdx) {
        return session.nextStaticNpcObjGuid(objIdx);
    }

    @Override
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return session.getHeroRuntime(heroObjGuid);
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        session.clearWantUseSkill(playerId);
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        session.setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
    }

    @Override
    public void clearMoveByPath(long playerId) {
        session.clearMoveByPath(playerId);
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        session.setAutoAttack(playerId, targetObjGuid, nowMillis);
    }

    @Override
    public boolean isAutoAttacking(long playerId) {
        return session.isAutoAttacking(playerId);
    }

    @Override
    public void clearAutoAttack(long playerId) {
        session.clearAutoAttack(playerId);
    }

    @Override
    public Long getLockedTarget(long playerGuid) {
        return session.getLockedTarget(playerGuid);
    }

    @Override
    public void onGuideHeroDead(long heroObjGuid) {
        session.onGuideHeroDead(heroObjGuid);
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return session.supportsGuideBattleSpecialization();
    }

    @Override
    public GuideBattleEventRule enableGuideBattleEventRule() {
        return session.enableGuideBattleEventRule();
    }

    @Override
    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        session.setGuideHeroInvincible(heroObjGuid, invincible);
    }

    @Override
    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        session.allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        session.enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        session.disableGuideBornSoldierByCloseStep(closeStepId);
    }

    @Override
    public boolean rebornHero(long heroObjGuid) {
        return session.rebornHero(heroObjGuid);
    }

    @Override
    public BattleFinishRulesService getFinishRules() {
        return session.getFinishRules();
    }

    @Override
    public void requestBattleFinish(int winnerCamp, String reason) {
        session.requestBattleFinish(winnerCamp, reason);
    }

    @Override
    public void addHeroAssist(long heroObjGuid) {
        session.addHeroAssist(heroObjGuid);
    }

    @Override
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        session.setBattleRushDelayMillis(battleRushDelayMillis);
    }

    @Override
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds, int num,
        boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
        session.registerCommonWildMonsterSpawnPoint(pointId, level, npcTypeIds, num, random, bornPos, bornDir,
            refreshTimeMillis);
    }

    @Override
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        session.setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    @Override
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        session.beginReliving(unit, reliveEndTimeMillis);
    }

    @Override
    public void endReliving(GameUnit unit) {
        session.endReliving(unit);
    }

    @Override
    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        session.notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
    }

    @Override
    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        session.notifySkillModelStartForceMoveStop(guid, effectId, pos);
    }

    @Override
    public void notifySkillModelStartForceMoveTeleport(long guid, int effectId, Position beginPos,
        Vector3 beginDir, Position tarPos) {
        session.notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir, tarPos);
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
        session.notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
    }

    @Override
    public void notifySummonLifeTime(long anchorGuid, long npcGuid, int lifeTimeMs, int restTimeMs,
        Position pos, Vector3 dir) {
        session.notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId,
        int uniqueId, boolean useCasterPosAsStartPoint) {
        return session.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
            useCasterPosAsStartPoint);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId) {
        return session.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId);
    }

    @Override
    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        session.notifySkillModelPurification(guid, targetGuid, effectId);
    }

    @Override
    public void notifySkillInfoChanged(long heroObjGuid) {
        session.notifySkillInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyBlastHurt(long objGuid, int blastHp) {
        session.notifyBlastHurt(objGuid, blastHp);
    }

    @Override
    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        session.notifySkillModelStopLink(anchorGuid, uniqueId);
    }

    @Override
    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        session.notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
    }

    @Override
    public BattleNotifyService getNotifyService() {
        return session.getNotifyService();
    }

    @Override
    public void notifyFuryStateChanged(long heroObjGuid) {
        session.notifyFuryStateChanged(heroObjGuid);
    }

    @Override
    public GameUnitListener createUnitBroadcastListener(long objGuid) {
        return session.createUnitBroadcastListener(objGuid);
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        return session.submitMessage(playerId, messageId, messageBytes);
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        return session.submitMessage(playerId, messageId, messageBytes, ctx);
    }

    @Override
    public GameUnit getUnit(long objGuid) {
        return session.getUnit(objGuid);
    }

    @Override
    public Collection<GameUnit> getAllUnits() {
        return session.getAllUnits();
    }

    @Override
    public SkillManager getSkillManager(long objGuid) {
        return session.getSkillManager(objGuid);
    }

    @Override
    public StatusEffectManager getStatusEffectManager(long objGuid) {
        return session.getStatusEffectManager(objGuid);
    }

    @Override
    public Long getPlayerHeroObjGuid(long playerGuid) {
        return session.getPlayerHeroObjGuid(playerGuid);
    }

    @Override
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return session.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return session.isPlayerObserver(playerGuid);
    }

    @Override
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return session.getPlayerToHeroObjGuidMap();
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
        session.sendMsgToAllWatcher(objGuid, msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        session.sendMsgToAllWatcher(msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        session.sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        session.sendMsgToAllWatcher(msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
        session.sendMsgToWatchers(msg, msgId, watcherGuids);
    }

    @Override
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs) {
        session.sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId,
        Set<Long> watcherGuids, long delayTimeMs) {
        session.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        session.sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
    }

    @Override
    public void sendMsgToOB(Message msg, int msgId) {
        session.sendMsgToOB(msg, msgId);
    }

    @Override
    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        session.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
    }

    @Override
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.sendStateSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void notifyHeroInfoChanged(long heroObjGuid) {
        session.notifyHeroInfoChanged(heroObjGuid);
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
        session.notifyAltarBSIco(altarGuid, objType, opType);
    }

    @Override
    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {
        session.notifyBornSoler(objGuid, objType, campId, bornPos);
    }
}
