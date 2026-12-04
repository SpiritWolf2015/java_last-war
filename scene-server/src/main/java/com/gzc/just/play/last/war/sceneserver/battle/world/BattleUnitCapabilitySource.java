package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * 单位能力发布承载者：把 {@link BattleUnitContext} 与 {@link BattleGuideAccess} 的全部窄接口方法
 * 逐字委托回本场战斗根对象，作为单位单字段句柄与装配层注入源。
 *
 * <p>阶段 v3 声明层断链：本类只承接「对外发布能力」职责，自身无业务实现体、不持有根对象以外的
 * 运行态；门禁、子类覆写、自调用重载与 {@code bindBattleContext(this, ...)} 语义全部由根对象保持。
 * 早构造、只依赖根对象，运行期经 {@code session.attachServices} 解引用晚构造 service，编译期 DAG 零环。
 * 由 {@code BattleAssembler} 装配，不入编译期 Dagger 图。
 */
public class BattleUnitCapabilitySource implements BattleUnitContext, BattleGuideAccess, InBattleService {

    /** 能力发布目标：本场战斗根对象，运行期即 GuideBattleSession 实例（保留多态语义）。 */
    private final BattleSession session;

    /**
     * 由装配器在构造器最早期构造，仅依赖战斗根对象。
     *
     * @param session 本场战斗根对象
     */
    public BattleUnitCapabilitySource(BattleSession session) {
        this.session = session;
    }

    @Override
    public void activate(GameUnit unit) {
        session.activate(unit);
    }

    @Override
    public void addAssist(GameUnit unit) {
        session.addAssist(unit);
    }

    @Override
    public void addAttackSpeed(GameUnit unit, int value) {
        session.addAttackSpeed(unit, value);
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
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
            GameUnit startSkillUnit) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
            GameUnit startSkillUnit, Skill sourceSkill) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
            GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
            long nowMillis) {
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis);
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
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
    }

    @Override
    public void addHeroAssist(long heroObjGuid) {
        session.addHeroAssist(heroObjGuid);
    }

    @Override
    public void addKill(GameUnit unit, GameUnit victim) {
        session.addKill(unit, victim);
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        session.addKillNPC(unit);
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        session.addKillStreak(unit);
    }

    @Override
    public void addMagicAttack(GameUnit unit, int value) {
        session.addMagicAttack(unit, value);
    }

    @Override
    public void addMagicDefense(GameUnit unit, int value) {
        session.addMagicDefense(unit, value);
    }

    @Override
    public void addMoveSpeed(GameUnit unit, int value) {
        session.addMoveSpeed(unit, value);
    }

    @Override
    public void addPhysicalAttack(GameUnit unit, int value) {
        session.addPhysicalAttack(unit, value);
    }

    @Override
    public void addPhysicalDefense(GameUnit unit, int value) {
        session.addPhysicalDefense(unit, value);
    }

    @Override
    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        session.allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        session.applyBuyRebornSuccess(unit, cost);
    }

    @Override
    public void applyOccupyPathMoveIfNeeded(GameUnit unit) {
        session.applyOccupyPathMoveIfNeeded(unit);
    }

    @Override
    public void applyShield(GameUnit unit, int amount, long currentTimeMillis, long durationMillis, boolean stackable) {
        session.applyShield(unit, amount, currentTimeMillis, durationMillis, stackable);
    }

    @Override
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        session.beginReliving(unit, reliveEndTimeMillis);
    }

    @Override
    public void bindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId, long uniqueId) {
        session.bindGoodsPassiveUniqueId(unit, passiveSkillId, uniqueId);
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        return session.calculateBattlePower(unit);
    }

    @Override
    public boolean changePersonalCp(GameUnit unit, int delta) {
        return session.changePersonalCp(unit, delta);
    }

    @Override
    public boolean changeTeamCp(GameUnit unit, int delta) {
        return session.changeTeamCp(unit, delta);
    }

    @Override
    public void checkDeadState(GameUnit unit) {
        session.checkDeadState(unit);
    }

    @Override
    public boolean checkFuryRunTimeout(GameUnit unit, long currentTime) {
        return session.checkFuryRunTimeout(unit, currentTime);
    }

    @Override
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        return session.checkObjCanBeHurt(beHurtObj, atkObj);
    }

    @Override
    public int classifyHurtSourceType(GameUnit attacker) {
        return session.classifyHurtSourceType(attacker);
    }

    @Override
    public void clearAutoAttack(long playerId) {
        session.clearAutoAttack(playerId);
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        session.clearGoodsSlot(unit, pos);
    }

    @Override
    public void clearHoldNpcState(GameUnit unit) {
        session.clearHoldNpcState(unit);
    }

    @Override
    public void clearMoveByPath(long playerId) {
        session.clearMoveByPath(playerId);
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        session.clearRecentDamageTakenRecords(unit);
    }

    @Override
    public void clearShield(GameUnit unit) {
        session.clearShield(unit);
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        session.clearSkillSyncState(unit);
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        session.clearWantUseSkill(playerId);
    }

    @Override
    public void completeLoading(GameUnit unit) {
        session.completeLoading(unit);
    }

    @Override
    public boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        return session.consumeHealth(unit, amount, reason);
    }

    @Override
    public GameUnitListener createUnitBroadcastListener(long objGuid) {
        return session.createUnitBroadcastListener(objGuid);
    }

    @Override
    public void deactivate(GameUnit unit) {
        session.deactivate(unit);
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        session.demoteRobotAi(unit);
    }

    @Override
    public void destroy(GameUnit unit) {
        session.destroy(unit);
    }

    @Override
    public void die(GameUnit unit) {
        session.die(unit);
    }

    @Override
    public void die(GameUnit unit, GameUnit killer) {
        session.die(unit, killer);
    }

    @Override
    public void disableAI(GameUnit unit) {
        session.disableAI(unit);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        session.disableGuideBornSoldierByCloseStep(closeStepId);
    }

    @Override
    public void enableAI(GameUnit unit) {
        session.enableAI(unit);
    }

    @Override
    public GuideBattleEventRule enableGuideBattleEventRule() {
        return session.enableGuideBattleEventRule();
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        session.enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void endReliving(GameUnit unit) {
        session.endReliving(unit);
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        return session.ensureRobotAi(unit);
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        session.gainExperience(unit, amount);
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        session.gainGold(unit, amount);
    }

    @Override
    public BattleAiFactory getAiFactory() {
        return session.getAiFactory();
    }

    @Override
    public Collection<GameUnit> getAllUnits() {
        return session.getAllUnits();
    }

    @Override
    public AltarBornNpcConfigManager getAltarBornNpcConfig() {
        return session.getAltarBornNpcConfig();
    }

    @Override
    public long getBattleId() {
        return session.getBattleId();
    }

    @Override
    public BattleInfo getBattleInfo() {
        return session.getBattleInfo();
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
    public CommonWildMonsterConfigManager getCommonWildMonsterConfig() {
        return session.getCommonWildMonsterConfig();
    }

    @Override
    public long getCreationTime() {
        return session.getCreationTime();
    }

    @Override
    public long getCurrentBattleTimeMillis() {
        return session.getCurrentBattleTimeMillis();
    }

    @Override
    public BattleEffectFactory getEffectFactory() {
        return session.getEffectFactory();
    }

    @Override
    public BattleFinishRulesService getFinishRules() {
        return session.getFinishRules();
    }

    @Override
    public Position getFirstFreePosByPath(Position start, Position end, long ignoreObjGuid, boolean checkStatic,
            boolean checkDynamic) {
        return session.getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public GuideBornNpcConfigManager getGuideBornNpcConfig() {
        return session.getGuideBornNpcConfig();
    }

    @Override
    public GuideHurtBuildConfigManager getGuideHurtBuildConfig() {
        return session.getGuideHurtBuildConfig();
    }

    @Override
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return session.getHeroRuntime(heroObjGuid);
    }

    @Override
    public Long getLockedTarget(long playerGuid) {
        return session.getLockedTarget(playerGuid);
    }

    @Override
    public MapBaseConfigManager getMapBaseConfig() {
        return session.getMapBaseConfig();
    }

    @Override
    public Integer getMapId() {
        return session.getMapId();
    }

    @Override
    public BattleMapNpcManager getMapNpcManager() {
        return session.getMapNpcManager();
    }

    @Override
    public MapObjConfigManager getMapObjConfig() {
        return session.getMapObjConfig();
    }

    @Override
    public GridNavMap getNavMap() {
        return session.getNavMap();
    }

    @Override
    public BattleNotifyService getNotifyService() {
        return session.getNotifyService();
    }

    @Override
    public PassiveSkillConfigManager getPassiveSkillConfig() {
        return session.getPassiveSkillConfig();
    }

    @Override
    public PassiveSkillManager getPassiveSkillManager() {
        return session.getPassiveSkillManager();
    }

    @Override
    public Long getPlayerHeroObjGuid(long playerGuid) {
        return session.getPlayerHeroObjGuid(playerGuid);
    }

    @Override
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return session.getPlayerToHeroObjGuidMap();
    }

    @Override
    public Random getRandom() {
        return session.getRandom();
    }

    @Override
    public Set<Long> getRecentAttackerObjGuidsForAssist(GameUnit unit, long windowMs, long nowMillis) {
        return session.getRecentAttackerObjGuidsForAssist(unit, windowMs, nowMillis);
    }

    @Override
    public Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(GameUnit unit, long windowMs, long nowMillis) {
        return session.getRecentHeroAttackerObjGuidsForRobotAi(unit, windowMs, nowMillis);
    }

    @Override
    public RobotAiConfigManager getRobotAiConfig() {
        return session.getRobotAiConfig();
    }

    @Override
    public SightSystem getSightSystem() {
        return session.getSightSystem();
    }

    @Override
    public SkillConfigManager getSkillConfig() {
        return session.getSkillConfig();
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
    public GameUnit getUnit(long objGuid) {
        return session.getUnit(objGuid);
    }

    @Override
    public UnitConfigManager getUnitConfig() {
        return session.getUnitConfig();
    }

    @Override
    public BattleUnitFactory getUnitFactory() {
        return session.getUnitFactory();
    }

    @Override
    public void heal(GameUnit unit, int amount) {
        session.heal(unit, amount);
    }

    @Override
    public void heartBeat(GameUnit unit, long currentTime, int tickSpan) {
        session.heartBeat(unit, currentTime, tickSpan);
    }

    @Override
    public void initialize(GameUnit unit) {
        session.initialize(unit);
    }

    @Override
    public boolean isAutoAttacking(long playerId) {
        return session.isAutoAttacking(playerId);
    }

    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return session.isPlayerObserver(playerGuid);
    }

    @Override
    public void levelUp(GameUnit unit) {
        session.levelUp(unit);
    }

    @Override
    public void markPathFindFailed(GameUnit unit, long nowMillis) {
        session.markPathFindFailed(unit, nowMillis);
    }

    @Override
    public void modifyAttribute(GameUnit unit, AttributeType type, double delta) {
        session.modifyAttribute(unit, type, delta);
    }

    @Override
    public void moveToPosition(GameUnit unit, double targetX, double targetZ, double speed) {
        session.moveToPosition(unit, targetX, targetZ, speed);
    }

    @Override
    public void moveToPositionWithPath(GameUnit unit, List<WorldPoint> path, double targetX, double targetZ,
            double speed) {
        session.moveToPositionWithPath(unit, path, targetX, targetZ, speed);
    }

    @Override
    public void multiplyAttackSpeed(GameUnit unit, float multiplier) {
        session.multiplyAttackSpeed(unit, multiplier);
    }

    @Override
    public void multiplyMagicAttack(GameUnit unit, float multiplier) {
        session.multiplyMagicAttack(unit, multiplier);
    }

    @Override
    public void multiplyMagicDefense(GameUnit unit, float multiplier) {
        session.multiplyMagicDefense(unit, multiplier);
    }

    @Override
    public void multiplyMoveSpeed(GameUnit unit, float multiplier) {
        session.multiplyMoveSpeed(unit, multiplier);
    }

    @Override
    public void multiplyPhysicalAttack(GameUnit unit, float multiplier) {
        session.multiplyPhysicalAttack(unit, multiplier);
    }

    @Override
    public void multiplyPhysicalDefense(GameUnit unit, float multiplier) {
        session.multiplyPhysicalDefense(unit, multiplier);
    }

    @Override
    public int nextRandomInt(int bound) {
        return session.nextRandomInt(bound);
    }

    @Override
    public long nextStaticNpcObjGuid(int objIdx) {
        return session.nextStaticNpcObjGuid(objIdx);
    }

    @Override
    public long nextSummonObjGuid() {
        return session.nextSummonObjGuid();
    }

    @Override
    public int nextUniqueEffectId() {
        return session.nextUniqueEffectId();
    }

    @Override
    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        session.notifyAltarBSIco(altarGuid, objType, opType);
    }

    @Override
    public void notifyAttackSpeedChanged(GameUnit unit, int oldAttackSpeed, int newAttackSpeed) {
        session.notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    @Override
    public void notifyBlastHurt(long objGuid, int blastHp) {
        session.notifyBlastHurt(objGuid, blastHp);
    }

    @Override
    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {
        session.notifyBornSoler(objGuid, objType, campId, bornPos);
    }

    @Override
    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        session.notifyCurCp(targetGuid, personCp, teamCp);
    }

    @Override
    public void notifyFuryStateChanged(long heroObjGuid) {
        session.notifyFuryStateChanged(heroObjGuid);
    }

    @Override
    public void notifyHeroInfoChanged(long heroObjGuid) {
        session.notifyHeroInfoChanged(heroObjGuid);
    }

    @Override
    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        session.notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
    }

    @Override
    public void notifySkillInfoChanged(long heroObjGuid) {
        session.notifySkillInfoChanged(heroObjGuid);
    }

    @Override
    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        session.notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
    }

    @Override
    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        session.notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
    }

    @Override
    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        session.notifySkillModelPurification(guid, targetGuid, effectId);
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
    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        session.notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
    }

    @Override
    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        session.notifySkillModelStartForceMoveStop(guid, effectId, pos);
    }

    @Override
    public void notifySkillModelStartForceMoveTeleport(long guid, int effectId, Position beginPos, Vector3 beginDir,
            Position tarPos) {
        session.notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir, tarPos);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId) {
        return session.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId,
            boolean useCasterPosAsStartPoint) {
        return session.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
            useCasterPosAsStartPoint);
    }

    @Override
    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        session.notifySkillModelStopLink(anchorGuid, uniqueId);
    }

    @Override
    public void notifySummonLifeTime(long anchorGuid, long npcGuid, int lifeTimeMs, int restTimeMs, Position pos,
            Vector3 dir) {
        session.notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
    }

    @Override
    public void onDeath(GameUnit unit) {
        session.onDeath(unit);
    }

    @Override
    public void onGuideHeroDead(long heroObjGuid) {
        session.onGuideHeroDead(heroObjGuid);
    }

    @Override
    public void onHeartBeat(GameUnit unit, long currentTime, long deltaTime) {
        session.onHeartBeat(unit, currentTime, deltaTime);
    }

    @Override
    public boolean rebornHero(long heroObjGuid) {
        return session.rebornHero(heroObjGuid);
    }

    @Override
    public void recordDamageTakenForRobotAi(GameUnit unit, int actualDamage, GameUnit attacker, long nowMillis) {
        session.recordDamageTakenForRobotAi(unit, actualDamage, attacker, nowMillis);
    }

    @Override
    public void recordKillIfNeeded(GameUnit unit, GameUnit attacker, int beforeHp, boolean died) {
        session.recordKillIfNeeded(unit, attacker, beforeHp, died);
    }

    @Override
    public void recoverHealth(GameUnit unit, long currentTime, long deltaTime) {
        session.recoverHealth(unit, currentTime, deltaTime);
    }

    @Override
    public void recoverMana(GameUnit unit, long currentTime, long deltaTime) {
        session.recoverMana(unit, currentTime, deltaTime);
    }

    @Override
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds, int num,
            boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
        session.registerCommonWildMonsterSpawnPoint(pointId, level, npcTypeIds, num, random, bornPos, bornDir,
            refreshTimeMillis);
    }

    @Override
    public boolean registerUnit(GameUnit unit) {
        return session.registerUnit(unit);
    }

    @Override
    public void requestBattleFinish(int winnerCamp, String reason) {
        session.requestBattleFinish(winnerCamp, reason);
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        session.resetFuryOnEnterBattle(unit);
    }

    @Override
    public void resetGoodsStateAt(GameUnit unit, int pos) {
        session.resetGoodsStateAt(unit, pos);
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        session.resetKillStreak(unit);
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return session.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic,
            int maxRadiusCells) {
        return session.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
    }

    @Override
    public double[] resetPosByPath(long moverObjGuid, double startX, double startZ, double endX, double endZ,
            boolean checkStatic, boolean checkDynamic) {
        return session.resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic, checkDynamic);
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        return session.resolveAiKind(unit);
    }

    @Override
    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return session.resolveMasterAsHeroForEffects(master);
    }

    @Override
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return session.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount) {
        session.restoreHealth(unit, amount);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        session.restoreHealth(unit, amount, reason);
    }

    @Override
    public void restoreMana(GameUnit unit, int amount) {
        session.restoreMana(unit, amount);
    }

    @Override
    public void revive(GameUnit unit, int healthPercent) {
        session.revive(unit, healthPercent);
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        session.reviveHero(unit, healthPercent);
    }

    @Override
    public void reviveTo(GameUnit unit, int targetHp, int targetMp) {
        session.reviveTo(unit, targetHp, targetMp);
    }

    @Override
    public RobotSkillMemory robotSkillMemoryStore() {
        return session.robotSkillMemoryStore();
    }

    @Override
    public void selectHero(GameUnit unit) {
        session.selectHero(unit);
    }

    @Override
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        session.sendMsgToAllWatcher(msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
        session.sendMsgToAllWatcher(objGuid, msg, msgId);
    }

    @Override
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        session.sendMsgToAllWatcher(msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        session.sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
    }

    @Override
    public void sendMsgToOB(Message msg, int msgId) {
        session.sendMsgToOB(msg, msgId);
    }

    @Override
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        session.sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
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
    public void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId, Set<Long> watcherGuids,
            long delayTimeMs) {
        session.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
    }

    @Override
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        session.sendStateSnapshotToWatcher(watcherGuid, unit);
    }

    @Override
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        session.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        session.setAutoAttack(playerId, targetObjGuid, nowMillis);
    }

    @Override
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        session.setBattleRushDelayMillis(battleRushDelayMillis);
    }

    @Override
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        session.setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    @Override
    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        session.setGuideHeroInvincible(heroObjGuid, invincible);
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        session.setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
    }

    @Override
    public void setNavMap(GridNavMap navMap) {
        session.setNavMap(navMap);
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        return session.spendGold(unit, amount);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis) {
        session.startForceMove(unit, direction, speed, durationMillis);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis, boolean ifImpact) {
        session.startForceMove(unit, direction, speed, durationMillis, ifImpact);
    }

    @Override
    public void startForceMove(GameUnit unit, int effectId, Vector3 direction, double speed, long durationMillis,
            boolean ifImpact, MoveHolder holder) {
        session.startForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    @Override
    public void startMove(GameUnit unit, Vector3 direction, double speed) {
        session.startMove(unit, direction, speed);
    }

    @Override
    public void stopMove(GameUnit unit) {
        session.stopMove(unit);
    }

    @Override
    public void stopMove(GameUnit unit, boolean finished) {
        session.stopMove(unit, finished);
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
    public int sumDamageTakenForRobotAi(GameUnit unit, long windowMs, int sourceFilter, long nowMillis) {
        return session.sumDamageTakenForRobotAi(unit, windowMs, sourceFilter, nowMillis);
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return session.supportsGuideBattleSpecialization();
    }

    @Override
    public void swapGoodsSlots(GameUnit unit, int fromPos, int toPos) {
        session.swapGoodsSlots(unit, fromPos, toPos);
    }

    @Override
    public void takeDamage(GameUnit unit, int damage) {
        session.takeDamage(unit, damage);
    }

    @Override
    public void takeDamage(GameUnit unit, int damage, GameUnit attacker) {
        session.takeDamage(unit, damage, attacker);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage) {
        session.takeFinalDamage(unit, damage);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage, GameUnit attacker) {
        session.takeFinalDamage(unit, damage, attacker);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
            int rawHurtValue) {
        return session.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, rawHurtValue);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
            boolean critical, int rawHurtValue) {
        return session.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, critical, rawHurtValue);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
            boolean critical, int rawHurtValue, long currentTimeMillis) {
        return session.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, critical, rawHurtValue,
            currentTimeMillis);
    }

    @Override
    public void teleportTo(GameUnit unit, Position dst) {
        session.teleportTo(unit, dst);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        return session.tryEnterFuryRunState(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        return session.tryEnterFuryRunState(unit, currentTime);
    }

    @Override
    public boolean tryStartForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
            long durationMillis, boolean ifImpact, MoveHolder holder) {
        return session.tryStartForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    @Override
    public long unbindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId) {
        return session.unbindGoodsPassiveUniqueId(unit, passiveSkillId);
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        session.updateHeroPos(heroObjGuid, x, z, angle);
    }

    @Override
    public void updateMove(GameUnit unit, long currentTime, long deltaTime) {
        session.updateMove(unit, currentTime, deltaTime);
    }
}
