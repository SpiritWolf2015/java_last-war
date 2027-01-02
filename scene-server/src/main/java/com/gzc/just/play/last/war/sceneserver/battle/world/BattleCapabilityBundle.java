package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import javax.inject.Inject;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;
import lombok.AccessLevel;
import lombok.Getter;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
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
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitStatusEffectAccess;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 单位对象图能力域集合：按窄接口聚合本场战斗的具名承载者，并对外发布 15 个能力域契约。
 *
 * <p>替代原 BattleUnitContext 聚合接口与 BattleUnitCapabilitySource 万能转发类；
 * 每个能力方法委托到构造期注入的具名承载者，不再回根对象委托。
 */
@Getter
@BattleScope
public class BattleCapabilityBundle implements BattleCombatAccess, BattleMovementAccess, BattleUnitBehaviorAccess,
    BattleUnitLookup, BattleUnitSpaceLookup, BattleMessageGateway, BattlePlayerIntentLookup, BattleIdentityAccess,
    BattleConfigLookup, BattleRobotSkillMemoryAccess, BattleEffectChainAccess, BattleLifecycleAccess,
    BattleNotifyGateway, BattleOutboundGateway, BattleGuideAccess, BattleCommandAccess, InBattleService,
    BundleUnitContextAccess {

    @Getter(AccessLevel.NONE)
    private final UnitCapabilityProviderAccess capabilityProvider;

    private BattleCombatAccess combatAccess;
    private BattleMovementAccess movementAccess;
    private BattleUnitBehaviorAccess behaviorAccess;
    private BattleUnitLookup unitLookup;
    private BattleUnitSpaceLookup unitSpace;
    private BattleMessageGateway messageGateway;
    private BattlePlayerIntentLookup playerIntent;
    private BattleIdentityAccess identity;
    private BattleConfigLookup configLookup;
    private BattleRobotSkillMemoryAccess robotSkillMemory;
    private BattleEffectChainAccess effectChain;
    private BattleLifecycleAccess lifecycle;
    private BattleNotifyGateway notifyGateway;
    private BattleOutboundGateway outbound;
    private BattleGuideAccess guideAccess;
    private BattleCommandAccess commandAccess;

    /** 本场单位表（dao 层内存表），装配期绑定，供变更入口收口取用。 */
    private UnitTable unitTable;

    @Inject
    public BattleCapabilityBundle(
        BattleCombatAccess combatAccess,
        BattleMovementAccess movementAccess,
        BattleUnitBehaviorAccess behaviorAccess,
        BattleUnitLookup unitLookup,
        BattleUnitSpaceLookup unitSpace,
        BattleMessageGateway messageGateway,
        BattlePlayerIntentLookup playerIntent,
        BattleIdentityAccess identity,
        BattleConfigLookup configLookup,
        BattleRobotSkillMemoryAccess robotSkillMemory,
        BattleEffectChainAccess effectChain,
        BattleLifecycleAccess lifecycle,
        BattleNotifyGateway notifyGateway,
        BattleOutboundGateway outbound,
        BattleGuideAccess guideAccess,
        BattleCommandAccess commandAccess,
        UnitCapabilityProviderAccess capabilityProvider) {
        this.combatAccess = combatAccess;
        this.movementAccess = movementAccess;
        this.behaviorAccess = behaviorAccess;
        this.unitLookup = unitLookup;
        this.unitSpace = unitSpace;
        this.messageGateway = messageGateway;
        this.playerIntent = playerIntent;
        this.identity = identity;
        this.configLookup = configLookup;
        this.robotSkillMemory = robotSkillMemory;
        this.effectChain = effectChain;
        this.lifecycle = lifecycle;
        this.notifyGateway = notifyGateway;
        this.outbound = outbound;
        this.guideAccess = guideAccess;
        this.commandAccess = commandAccess;
        this.capabilityProvider = capabilityProvider;
    }

    @Override
    public void takeDamage(GameUnit unit, int damage) {
        combatAccess.takeDamage(unit, damage);
    }

    @Override
    public void takeDamage(GameUnit unit, int damage, GameUnit attacker) {
        combatAccess.takeDamage(unit, damage, attacker);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage, GameUnit attacker) {
        combatAccess.takeFinalDamage(unit, damage, attacker);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage) {
        combatAccess.takeFinalDamage(unit, damage);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
        boolean critical, int rawHurtValue, long currentTimeMillis) {
        return combatAccess.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, critical, rawHurtValue,
            currentTimeMillis);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
        int rawHurtValue) {
        return combatAccess.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, rawHurtValue);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker, boolean normalAttack,
        boolean critical, int rawHurtValue) {
        return combatAccess.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack, critical, rawHurtValue);
    }

    @Override
    public void heal(GameUnit unit, int amount) {
        combatAccess.heal(unit, amount);
    }

    @Override
    public void die(GameUnit unit) {
        combatAccess.die(unit);
    }

    @Override
    public void die(GameUnit unit, GameUnit killer) {
        combatAccess.die(unit, killer);
    }

    @Override
    public void revive(GameUnit unit, int healthPercent) {
        combatAccess.revive(unit, healthPercent);
    }

    @Override
    public void reviveTo(GameUnit unit, int targetHp, int targetMp) {
        combatAccess.reviveTo(unit, targetHp, targetMp);
    }

    @Override
    public void checkDeadState(GameUnit unit) {
        combatAccess.checkDeadState(unit);
    }

    @Override
    public void clearShield(GameUnit unit) {
        combatAccess.clearShield(unit);
    }

    @Override
    public void applyShield(GameUnit unit, int amount, long currentTimeMillis, long durationMillis, boolean stackable) {
        combatAccess.applyShield(unit, amount, currentTimeMillis, durationMillis, stackable);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount) {
        combatAccess.restoreHealth(unit, amount);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        combatAccess.restoreHealth(unit, amount, reason);
    }

    @Override
    public boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        return combatAccess.consumeHealth(unit, amount, reason);
    }

    @Override
    public void restoreMana(GameUnit unit, int amount) {
        combatAccess.restoreMana(unit, amount);
    }

    @Override
    public void modifyAttribute(GameUnit unit, AttributeType type, double delta) {
        combatAccess.modifyAttribute(unit, type, delta);
    }

    @Override
    public void addPhysicalAttack(GameUnit unit, int value) {
        combatAccess.addPhysicalAttack(unit, value);
    }

    @Override
    public void multiplyPhysicalAttack(GameUnit unit, float multiplier) {
        combatAccess.multiplyPhysicalAttack(unit, multiplier);
    }

    @Override
    public void addMagicAttack(GameUnit unit, int value) {
        combatAccess.addMagicAttack(unit, value);
    }

    @Override
    public void multiplyMagicAttack(GameUnit unit, float multiplier) {
        combatAccess.multiplyMagicAttack(unit, multiplier);
    }

    @Override
    public void addPhysicalDefense(GameUnit unit, int value) {
        combatAccess.addPhysicalDefense(unit, value);
    }

    @Override
    public void multiplyPhysicalDefense(GameUnit unit, float multiplier) {
        combatAccess.multiplyPhysicalDefense(unit, multiplier);
    }

    @Override
    public void addMagicDefense(GameUnit unit, int value) {
        combatAccess.addMagicDefense(unit, value);
    }

    @Override
    public void multiplyMagicDefense(GameUnit unit, float multiplier) {
        combatAccess.multiplyMagicDefense(unit, multiplier);
    }

    @Override
    public void addMoveSpeed(GameUnit unit, int value) {
        combatAccess.addMoveSpeed(unit, value);
    }

    @Override
    public void multiplyMoveSpeed(GameUnit unit, float multiplier) {
        combatAccess.multiplyMoveSpeed(unit, multiplier);
    }

    @Override
    public void addAttackSpeed(GameUnit unit, int value) {
        combatAccess.addAttackSpeed(unit, value);
    }

    @Override
    public void multiplyAttackSpeed(GameUnit unit, float multiplier) {
        combatAccess.multiplyAttackSpeed(unit, multiplier);
    }

    @Override
    public boolean changePersonalCp(GameUnit unit, int delta) {
        return combatAccess.changePersonalCp(unit, delta);
    }

    @Override
    public boolean changeTeamCp(GameUnit unit, int delta) {
        return combatAccess.changeTeamCp(unit, delta);
    }

    @Override
    public void addKill(GameUnit unit, GameUnit victim) {
        combatAccess.addKill(unit, victim);
    }

    @Override
    public void recordKillIfNeeded(GameUnit unit, GameUnit attacker, int beforeHp, boolean died) {
        combatAccess.recordKillIfNeeded(unit, attacker, beforeHp, died);
    }

    @Override
    public void notifyAttackSpeedChanged(GameUnit unit, int oldAttackSpeed, int newAttackSpeed) {
        combatAccess.notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    @Override
    public void recoverHealth(GameUnit unit, long currentTime, long deltaTime) {
        combatAccess.recoverHealth(unit, currentTime, deltaTime);
    }

    @Override
    public void recoverMana(GameUnit unit, long currentTime, long deltaTime) {
        combatAccess.recoverMana(unit, currentTime, deltaTime);
    }

    @Override
    public void heartBeat(GameUnit unit, long currentTime, int tickSpan) {
        combatAccess.heartBeat(unit, currentTime, tickSpan);
    }

    @Override
    public void initialize(GameUnit unit) {
        combatAccess.initialize(unit);
    }

    @Override
    public void destroy(GameUnit unit) {
        combatAccess.destroy(unit);
    }

    @Override
    public void onHeartBeat(GameUnit unit, long currentTime, long deltaTime) {
        combatAccess.onHeartBeat(unit, currentTime, deltaTime);
    }

    @Override
    public void stopMove(GameUnit unit) {
        movementAccess.stopMove(unit);
    }

    @Override
    public void stopMove(GameUnit unit, boolean finished) {
        movementAccess.stopMove(unit, finished);
    }

    @Override
    public void teleportTo(GameUnit unit, Position dst) {
        movementAccess.teleportTo(unit, dst);
    }

    @Override
    public void markPathFindFailed(GameUnit unit, long nowMillis) {
        movementAccess.markPathFindFailed(unit, nowMillis);
    }

    @Override
    public void startMove(GameUnit unit, Vector3 direction, double speed) {
        movementAccess.startMove(unit, direction, speed);
    }

    @Override
    public void moveToPosition(GameUnit unit, double targetX, double targetZ, double speed) {
        movementAccess.moveToPosition(unit, targetX, targetZ, speed);
    }

    @Override
    public void moveToPositionWithPath(GameUnit unit, List<WorldPoint> path, double targetX, double targetZ,
        double speed) {
        movementAccess.moveToPositionWithPath(unit, path, targetX, targetZ, speed);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis) {
        movementAccess.startForceMove(unit, direction, speed, durationMillis);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis, boolean ifImpact) {
        movementAccess.startForceMove(unit, direction, speed, durationMillis, ifImpact);
    }

    @Override
    public void startForceMove(GameUnit unit, int effectId, Vector3 direction, double speed, long durationMillis,
        boolean ifImpact, MoveHolder holder) {
        movementAccess.startForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    @Override
    public boolean tryStartForceMove(GameUnit unit, int effectId, Vector3 direction, double speed, long durationMillis,
        boolean ifImpact, MoveHolder holder) {
        return movementAccess.tryStartForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    @Override
    public void updateMove(GameUnit unit, long currentTime, long deltaTime) {
        movementAccess.updateMove(unit, currentTime, deltaTime);
    }

    @Override
    public void activate(GameUnit unit) {
        behaviorAccess.activate(unit);
    }

    @Override
    public void deactivate(GameUnit unit) {
        behaviorAccess.deactivate(unit);
    }

    @Override
    public void recordDamageTakenForRobotAi(GameUnit unit, int actualDamage, GameUnit attacker, long nowMillis) {
        behaviorAccess.recordDamageTakenForRobotAi(unit, actualDamage, attacker, nowMillis);
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        behaviorAccess.clearRecentDamageTakenRecords(unit);
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        behaviorAccess.clearSkillSyncState(unit);
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        behaviorAccess.gainExperience(unit, amount);
    }

    @Override
    public void levelUp(GameUnit unit) {
        behaviorAccess.levelUp(unit);
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        behaviorAccess.gainGold(unit, amount);
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        return behaviorAccess.spendGold(unit, amount);
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        behaviorAccess.applyBuyRebornSuccess(unit, cost);
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        behaviorAccess.addKillNPC(unit);
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        behaviorAccess.addKillStreak(unit);
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        behaviorAccess.resetKillStreak(unit);
    }

    @Override
    public void addAssist(GameUnit unit) {
        behaviorAccess.addAssist(unit);
    }

    @Override
    public void selectHero(GameUnit unit) {
        behaviorAccess.selectHero(unit);
    }

    @Override
    public void completeLoading(GameUnit unit) {
        behaviorAccess.completeLoading(unit);
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        return behaviorAccess.calculateBattlePower(unit);
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        behaviorAccess.reviveHero(unit, healthPercent);
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        behaviorAccess.clearGoodsSlot(unit, pos);
    }

    @Override
    public void bindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId, long uniqueId) {
        behaviorAccess.bindGoodsPassiveUniqueId(unit, passiveSkillId, uniqueId);
    }

    @Override
    public long unbindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId) {
        return behaviorAccess.unbindGoodsPassiveUniqueId(unit, passiveSkillId);
    }

    @Override
    public void resetGoodsStateAt(GameUnit unit, int pos) {
        behaviorAccess.resetGoodsStateAt(unit, pos);
    }

    @Override
    public void swapGoodsSlots(GameUnit unit, int fromPos, int toPos) {
        behaviorAccess.swapGoodsSlots(unit, fromPos, toPos);
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        behaviorAccess.resetFuryOnEnterBattle(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        return behaviorAccess.tryEnterFuryRunState(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        return behaviorAccess.tryEnterFuryRunState(unit, currentTime);
    }

    @Override
    public boolean checkFuryRunTimeout(GameUnit unit, long currentTime) {
        return behaviorAccess.checkFuryRunTimeout(unit, currentTime);
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        behaviorAccess.demoteRobotAi(unit);
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        return behaviorAccess.ensureRobotAi(unit);
    }

    @Override
    public void clearHoldNpcState(GameUnit unit) {
        behaviorAccess.clearHoldNpcState(unit);
    }

    @Override
    public void applyOccupyPathMoveIfNeeded(GameUnit unit) {
        behaviorAccess.applyOccupyPathMoveIfNeeded(unit);
    }

    @Override
    public void onDeath(GameUnit unit) {
        behaviorAccess.onDeath(unit);
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        return behaviorAccess.resolveAiKind(unit);
    }

    @Override
    public void enableAI(GameUnit unit) {
        behaviorAccess.enableAI(unit);
    }

    @Override
    public void disableAI(GameUnit unit) {
        behaviorAccess.disableAI(unit);
    }

    @Override
    public int classifyHurtSourceType(GameUnit attacker) {
        return behaviorAccess.classifyHurtSourceType(attacker);
    }

    @Override
    public int sumDamageTakenForRobotAi(GameUnit unit, long windowMs, int sourceFilter, long nowMillis) {
        return behaviorAccess.sumDamageTakenForRobotAi(unit, windowMs, sourceFilter, nowMillis);
    }

    @Override
    public Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(GameUnit unit, long windowMs, long nowMillis) {
        return behaviorAccess.getRecentHeroAttackerObjGuidsForRobotAi(unit, windowMs, nowMillis);
    }

    @Override
    public Set<Long> getRecentAttackerObjGuidsForAssist(GameUnit unit, long windowMs, long nowMillis) {
        return behaviorAccess.getRecentAttackerObjGuidsForAssist(unit, windowMs, nowMillis);
    }

    @Override
    public GameUnit getUnit(long objGuid) {
        return unitLookup.getUnit(objGuid);
    }

    @Override
    public Collection<GameUnit> getAllUnits() {
        return unitLookup.getAllUnits();
    }

    @Override
    public UnitSkillManagerAccess getSkillManager(long objGuid) {
        return unitLookup.getSkillManager(objGuid);
    }

    @Override
    public UnitStatusEffectAccess getStatusEffectManager(long objGuid) {
        return unitLookup.getStatusEffectManager(objGuid);
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic,
        int maxRadiusCells) {
        return unitSpace.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
    }

    @Override
    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return unitSpace.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public double[] resetPosByPath(long moverObjGuid, double startX, double startZ, double endX, double endZ,
        boolean checkStatic, boolean checkDynamic) {
        return unitSpace.resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic, checkDynamic);
    }

    @Override
    public Position getFirstFreePosByPath(Position start, Position end, long ignoreObjGuid, boolean checkStatic,
        boolean checkDynamic) {
        return unitSpace.getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    @Override
    public boolean registerUnit(GameUnit unit) {
        return commandAccess.registerUnit(unit);
    }

    @Override
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        return unitSpace.checkObjCanBeHurt(beHurtObj, atkObj);
    }

    @Override
    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return unitSpace.resolveMasterAsHeroForEffects(master);
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        commandAccess.updateHeroPos(heroObjGuid, x, z, angle);
    }

    @Override
    public BattleMapNpcManager getMapNpcManager() {
        return unitSpace.getMapNpcManager();
    }

    @Override
    public GridNavMap getNavMap() {
        return unitSpace.getNavMap();
    }

    @Override
    public void setNavMap(GridNavMap navMap) {
        unitSpace.setNavMap(navMap);
    }

    @Override
    public long nextStaticNpcObjGuid(int objIdx) {
        return unitSpace.nextStaticNpcObjGuid(objIdx);
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        return messageGateway.submitMessage(playerId, messageId, messageBytes);
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        return messageGateway.submitMessage(playerId, messageId, messageBytes, ctx);
    }

    @Override
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return playerIntent.getHeroRuntime(heroObjGuid);
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        commandAccess.clearWantUseSkill(playerId);
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        commandAccess.setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
    }

    @Override
    public void clearMoveByPath(long playerId) {
        commandAccess.clearMoveByPath(playerId);
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        commandAccess.setAutoAttack(playerId, targetObjGuid, nowMillis);
    }

    @Override
    public boolean isAutoAttacking(long playerId) {
        return playerIntent.isAutoAttacking(playerId);
    }

    @Override
    public void clearAutoAttack(long playerId) {
        commandAccess.clearAutoAttack(playerId);
    }

    @Override
    public Long getLockedTarget(long playerGuid) {
        return playerIntent.getLockedTarget(playerGuid);
    }

    @Override
    public Long getPlayerHeroObjGuid(long playerGuid) {
        return playerIntent.getPlayerHeroObjGuid(playerGuid);
    }

    @Override
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return playerIntent.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return playerIntent.isPlayerObserver(playerGuid);
    }

    @Override
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return playerIntent.getPlayerToHeroObjGuidMap();
    }

    @Override
    public long getBattleId() {
        return identity.getBattleId();
    }

    @Override
    public BattleInfo getBattleInfo() {
        return identity.getBattleInfo();
    }

    @Override
    public Integer getMapId() {
        return identity.getMapId();
    }

    @Override
    public long getCreationTime() {
        return identity.getCreationTime();
    }

    @Override
    public long getCurrentBattleTimeMillis() {
        return identity.getCurrentBattleTimeMillis();
    }

    @Override
    public Random getRandom() {
        return identity.getRandom();
    }

    @Override
    public int nextRandomInt(int bound) {
        return identity.nextRandomInt(bound);
    }

    @Override
    public long nextSummonObjGuid() {
        return identity.nextSummonObjGuid();
    }

    @Override
    public int nextUniqueEffectId() {
        return identity.nextUniqueEffectId();
    }

    @Override
    public UnitConfigManager getUnitConfig() {
        return configLookup.getUnitConfig();
    }

    @Override
    public SkillConfigManager getSkillConfig() {
        return configLookup.getSkillConfig();
    }

    @Override
    public RobotAiConfigManager getRobotAiConfig() {
        return configLookup.getRobotAiConfig();
    }

    @Override
    public PassiveSkillConfigManager getPassiveSkillConfig() {
        return configLookup.getPassiveSkillConfig();
    }

    @Override
    public MapObjConfigManager getMapObjConfig() {
        return configLookup.getMapObjConfig();
    }

    @Override
    public AltarBornNpcConfigManager getAltarBornNpcConfig() {
        return configLookup.getAltarBornNpcConfig();
    }

    @Override
    public CommonWildMonsterConfigManager getCommonWildMonsterConfig() {
        return configLookup.getCommonWildMonsterConfig();
    }

    @Override
    public GuideHurtBuildConfigManager getGuideHurtBuildConfig() {
        return configLookup.getGuideHurtBuildConfig();
    }

    @Override
    public GuideBornNpcConfigManager getGuideBornNpcConfig() {
        return configLookup.getGuideBornNpcConfig();
    }

    @Override
    public MapBaseConfigManager getMapBaseConfig() {
        return configLookup.getMapBaseConfig();
    }

    @Override
    public RobotSkillMemory robotSkillMemoryStore() {
        return robotSkillMemory.robotSkillMemoryStore();
    }

    @Override
    public PassiveSkillManager getPassiveSkillManager() {
        return effectChain.getPassiveSkillManager();
    }

    @Override
    public SightSystem getSightSystem() {
        return effectChain.getSightSystem();
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis) {
        effectChain.addEffect(effect, nowMillis);
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        commandAccess.addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
        effectChain.addEffectsFromCfg(effectIds, caster, targets, nowMillis);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit) {
        effectChain.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit, Skill sourceSkill) {
        effectChain.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir) {
        effectChain.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit) {
        effectChain.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill) {
        effectChain.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir) {
        effectChain.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis) {
        effectChain.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis);
    }

    @Override
    public BattleUnitFactory getUnitFactory() {
        return effectChain.getUnitFactory();
    }

    @Override
    public BattleCapabilityBundle capabilityBundle() {
        return this;
    }

    @Override
    public BattleAiFactory getAiFactory() {
        return effectChain.getAiFactory();
    }

    /** 装配期绑定本场单位表，使变更入口可经能力域集合取用 dao 层具名更新方法。 */
    public void bindUnitTable(UnitTable unitTable) {
        this.unitTable = unitTable;
    }

    /** 读取本场能力域提供者（图构造时注入）。 */
    @Override
    public UnitCapabilityProviderAccess capabilityProvider() {
        return capabilityProvider;
    }

    @Override
    public BattleEffectFactory getEffectFactory() {
        return effectChain.getEffectFactory();
    }

    @Override
    public boolean rebornHero(long heroObjGuid) {
        return lifecycle.rebornHero(heroObjGuid);
    }

    @Override
    public BattleFinishRulesService getFinishRules() {
        return lifecycle.getFinishRules();
    }

    @Override
    public void requestBattleFinish(int winnerCamp, String reason) {
        lifecycle.requestBattleFinish(winnerCamp, reason);
    }

    @Override
    public void addHeroAssist(long heroObjGuid) {
        lifecycle.addHeroAssist(heroObjGuid);
    }

    @Override
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        lifecycle.setBattleRushDelayMillis(battleRushDelayMillis);
    }

    @Override
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds, int num,
        boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
        commandAccess.registerCommonWildMonsterSpawnPoint(pointId,
            level,
            npcTypeIds,
            num,
            random,
            bornPos,
            bornDir,
            refreshTimeMillis);
    }

    @Override
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        commandAccess.setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    @Override
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        lifecycle.beginReliving(unit, reliveEndTimeMillis);
    }

    @Override
    public void endReliving(GameUnit unit) {
        lifecycle.endReliving(unit);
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
    public void notifySkillModelStartForceMoveTeleport(long guid, int effectId, Position beginPos, Vector3 beginDir,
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
    public void notifySummonLifeTime(long anchorGuid, long npcGuid, int lifeTimeMs, int restTimeMs, Position pos,
        Vector3 dir) {
        notifyGateway.notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
    }

    @Override
    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId,
        boolean useCasterPosAsStartPoint) {
        return notifyGateway.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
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
    public void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId, Set<Long> watcherGuids,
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

    @Override
    public void onGuideHeroDead(long heroObjGuid) {
        guideAccess.onGuideHeroDead(heroObjGuid);
    }

    @Override
    public boolean supportsGuideBattleSpecialization() {
        return guideAccess.supportsGuideBattleSpecialization();
    }

    @Override
    public GuideBattleEventRule enableGuideBattleEventRule() {
        return guideAccess.enableGuideBattleEventRule();
    }

    @Override
    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        guideAccess.setGuideHeroInvincible(heroObjGuid, invincible);
    }

    @Override
    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        guideAccess.allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        commandAccess.enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        commandAccess.disableGuideBornSoldierByCloseStep(closeStepId);
    }
    @Override
    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        commandAccess.setPlayerIsAi(playerGuid, isAi);
    }

    @Override
    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        commandAccess.updateAltarHeldNpcIcon(altarGuid, objType, ownerGuid, enabled);
    }

    @Override
    public void sendReconnectWorldSnapshots(long playerGuid) {
        commandAccess.sendReconnectWorldSnapshots(playerGuid);
    }

    @Override
    public void sendReconnectHeroPrivateSnapshots(long playerGuid) {
        commandAccess.sendReconnectHeroPrivateSnapshots(playerGuid);
    }

    @Override
    public void sendReconnectHeroFurySnapshots(long playerGuid) {
        commandAccess.sendReconnectHeroFurySnapshots(playerGuid);
    }

    @Override
    public void bindPlayerHeroObjGuid(long playerId, long heroObjGuid) {
        commandAccess.bindPlayerHeroObjGuid(playerId, heroObjGuid);
    }

    @Override
    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        commandAccess.initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle);
    }

    @Override
    public void setWantUseSkill(long playerId, int skillId, long targetObjGuid, double targetX,
        double targetZ, long nowMillis) {
        commandAccess.setWantUseSkill(playerId, skillId, targetObjGuid, targetX, targetZ, nowMillis);
    }

    @Override
    public void refreshWantUseSkillMoveTarget(long playerId, double targetX, double targetZ, long nowMillis) {
        commandAccess.refreshWantUseSkillMoveTarget(playerId, targetX, targetZ, nowMillis);
    }

    @Override
    public void setStandAttack(long playerId, long nowMillis) {
        commandAccess.setStandAttack(playerId, nowMillis);
    }

    @Override
    public void clearStandAttack(long playerId) {
        commandAccess.clearStandAttack(playerId);
    }

    @Override
    public void unregisterUnit(long objGuid, String reason) {
        commandAccess.unregisterUnit(objGuid, reason);
    }

    @Override
    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        commandAccess.bindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void unbindChildSightObject(long parentObjGuid, long childObjGuid) {
        commandAccess.unbindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        commandAccess.setLockedTarget(playerGuid, targetObjGuid);
    }

    @Override
    public void setPlayerObserver(long playerGuid, boolean isObserver) {
        commandAccess.setPlayerObserver(playerGuid, isObserver);
    }
}
