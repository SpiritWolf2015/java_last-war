package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;
import java.util.Set;
import javax.inject.Inject;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * 单位战斗 / 移动 / 行为能力承载者：把 {@link BattleCombatAccess}、
 * {@link BattleMovementAccess}、{@link BattleUnitBehaviorAccess} 共 94 个实现体
 * 从 {@code BattleSession} 迁出，根对象只保留门面委托。
 *
 * <p>阶段 B 3.3：三个 service 自身已 implements 对应窄接口，承载者逐字委托到同一实例。
 * 三个 service 原为 {@code BattleSession} 自持的 final 字段，本批一并由
 * {@code BattleAssembler} 装配，承载者与根对象持有同一份 service，避免状态分裂。
 * 承载者由装配器创建、不入编译期图（与 design D8 / D11 一致）。
 */
@BattleScope
public class BattleUnitCapabilityGatewayImpl implements BattleCombatAccess, BattleMovementAccess,
    BattleUnitBehaviorAccess, InBattleController {

    private final BattleUnitCombatService combatService;

    private final BattleUnitMovementService movementService;

    private final BattleUnitBehaviorService behaviorService;

    /**
     * 由装配器注入本场战斗唯一的三个单位逻辑服务。
     *
     * @param combatService 单位战斗逻辑服务
     * @param movementService 单位移动逻辑服务
     * @param behaviorService 单位行为逻辑服务
     */
    @Inject
    public BattleUnitCapabilityGatewayImpl(BattleUnitCombatService combatService,
        BattleUnitMovementService movementService, BattleUnitBehaviorService behaviorService) {
        this.combatService = combatService;
        this.movementService = movementService;
        this.behaviorService = behaviorService;
    }

    @Override
    public void takeDamage(GameUnit unit, int damage) {
        combatService.takeDamage(unit, damage);
    }

    @Override
    public void takeDamage(GameUnit unit, int damage, GameUnit attacker) {
        combatService.takeDamage(unit, damage, attacker);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage, GameUnit attacker) {
        combatService.takeFinalDamage(unit, damage, attacker);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage) {
        combatService.takeFinalDamage(unit, damage);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, boolean critical, int rawHurtValue, long currentTimeMillis) {
        return combatService.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
            critical, rawHurtValue, currentTimeMillis);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, int rawHurtValue) {
        return combatService.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
            rawHurtValue);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, boolean critical, int rawHurtValue) {
        return combatService.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
            critical, rawHurtValue);
    }

    @Override
    public void heal(GameUnit unit, int amount) {
        combatService.heal(unit, amount);
    }

    @Override
    public void die(GameUnit unit) {
        combatService.die(unit);
    }

    @Override
    public void die(GameUnit unit, GameUnit killer) {
        combatService.die(unit, killer);
    }

    @Override
    public void revive(GameUnit unit, int healthPercent) {
        combatService.revive(unit, healthPercent);
    }

    @Override
    public void reviveTo(GameUnit unit, int targetHp, int targetMp) {
        combatService.reviveTo(unit, targetHp, targetMp);
    }

    @Override
    public void checkDeadState(GameUnit unit) {
        combatService.checkDeadState(unit);
    }

    @Override
    public void clearShield(GameUnit unit) {
        combatService.clearShield(unit);
    }

    @Override
    public void applyShield(GameUnit unit, int amount, long currentTimeMillis,
        long durationMillis, boolean stackable) {
        combatService.applyShield(unit, amount, currentTimeMillis, durationMillis, stackable);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount) {
        combatService.restoreHealth(unit, amount);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        combatService.restoreHealth(unit, amount, reason);
    }

    @Override
    public boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        return combatService.consumeHealth(unit, amount, reason);
    }

    @Override
    public void restoreMana(GameUnit unit, int amount) {
        combatService.restoreMana(unit, amount);
    }

    @Override
    public void modifyAttribute(GameUnit unit, AttributeType type, double delta) {
        combatService.modifyAttribute(unit, type, delta);
    }

    @Override
    public void addPhysicalAttack(GameUnit unit, int value) {
        combatService.addPhysicalAttack(unit, value);
    }

    @Override
    public void multiplyPhysicalAttack(GameUnit unit, float multiplier) {
        combatService.multiplyPhysicalAttack(unit, multiplier);
    }

    @Override
    public void addMagicAttack(GameUnit unit, int value) {
        combatService.addMagicAttack(unit, value);
    }

    @Override
    public void multiplyMagicAttack(GameUnit unit, float multiplier) {
        combatService.multiplyMagicAttack(unit, multiplier);
    }

    @Override
    public void addPhysicalDefense(GameUnit unit, int value) {
        combatService.addPhysicalDefense(unit, value);
    }

    @Override
    public void multiplyPhysicalDefense(GameUnit unit, float multiplier) {
        combatService.multiplyPhysicalDefense(unit, multiplier);
    }

    @Override
    public void addMagicDefense(GameUnit unit, int value) {
        combatService.addMagicDefense(unit, value);
    }

    @Override
    public void multiplyMagicDefense(GameUnit unit, float multiplier) {
        combatService.multiplyMagicDefense(unit, multiplier);
    }

    @Override
    public void addMoveSpeed(GameUnit unit, int value) {
        combatService.addMoveSpeed(unit, value);
    }

    @Override
    public void multiplyMoveSpeed(GameUnit unit, float multiplier) {
        combatService.multiplyMoveSpeed(unit, multiplier);
    }

    @Override
    public void addAttackSpeed(GameUnit unit, int value) {
        combatService.addAttackSpeed(unit, value);
    }

    @Override
    public void multiplyAttackSpeed(GameUnit unit, float multiplier) {
        combatService.multiplyAttackSpeed(unit, multiplier);
    }

    @Override
    public boolean changePersonalCp(GameUnit unit, int delta) {
        return combatService.changePersonalCp(unit, delta);
    }

    @Override
    public boolean changeTeamCp(GameUnit unit, int delta) {
        return combatService.changeTeamCp(unit, delta);
    }

    @Override
    public void addKill(GameUnit unit, GameUnit victim) {
        combatService.addKill(unit, victim);
    }

    @Override
    public void recordKillIfNeeded(GameUnit unit, GameUnit attacker, int beforeHp, boolean died) {
        combatService.recordKillIfNeeded(unit, attacker, beforeHp, died);
    }

    @Override
    public void notifyAttackSpeedChanged(GameUnit unit, int oldAttackSpeed, int newAttackSpeed) {
        combatService.notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    @Override
    public void recoverHealth(GameUnit unit, long currentTime, long deltaTime) {
        combatService.recoverHealth(unit, currentTime, deltaTime);
    }

    @Override
    public void recoverMana(GameUnit unit, long currentTime, long deltaTime) {
        combatService.recoverMana(unit, currentTime, deltaTime);
    }

    @Override
    public void heartBeat(GameUnit unit, long currentTime, int tickSpan) {
        combatService.heartBeat(unit, currentTime, tickSpan);
    }

    @Override
    public void initialize(GameUnit unit) {
        combatService.initialize(unit);
    }

    @Override
    public void destroy(GameUnit unit) {
        combatService.destroy(unit);
    }

    @Override
    public void onHeartBeat(GameUnit unit, long currentTime, long deltaTime) {
        combatService.onHeartBeat(unit, currentTime, deltaTime);
    }

    @Override
    public void stopMove(GameUnit unit) {
        movementService.stopMove(unit);
    }

    @Override
    public void stopMove(GameUnit unit, boolean finished) {
        movementService.stopMove(unit, finished);
    }

    @Override
    public void teleportTo(GameUnit unit, Position dst) {
        movementService.teleportTo(unit, dst);
    }

    @Override
    public void markPathFindFailed(GameUnit unit, long nowMillis) {
        movementService.markPathFindFailed(unit, nowMillis);
    }

    @Override
    public void startMove(GameUnit unit, Vector3 direction, double speed) {
        movementService.startMove(unit, direction, speed);
    }

    @Override
    public void moveToPosition(GameUnit unit, double targetX, double targetZ, double speed) {
        movementService.moveToPosition(unit, targetX, targetZ, speed);
    }

    @Override
    public void moveToPositionWithPath(GameUnit unit, List<WorldPoint> path,
        double targetX, double targetZ, double speed) {
        movementService.moveToPositionWithPath(unit, path, targetX, targetZ, speed);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis) {
        movementService.startForceMove(unit, direction, speed, durationMillis);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact) {
        movementService.startForceMove(unit, direction, speed, durationMillis, ifImpact);
    }

    @Override
    public void startForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact, MoveHolder holder) {
        movementService.startForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    @Override
    public boolean tryStartForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact, MoveHolder holder) {
        return movementService.tryStartForceMove(unit, effectId, direction, speed, durationMillis,
            ifImpact, holder);
    }

    @Override
    public void updateMove(GameUnit unit, long currentTime, long deltaTime) {
        movementService.updateMove(unit, currentTime, deltaTime);
    }

    @Override
    public void activate(GameUnit unit) {
        behaviorService.activate(unit);
    }

    @Override
    public void deactivate(GameUnit unit) {
        behaviorService.deactivate(unit);
    }

    @Override
    public void recordDamageTakenForRobotAi(GameUnit unit, int actualDamage, GameUnit attacker, long nowMillis) {
        behaviorService.recordDamageTakenForRobotAi(unit, actualDamage, attacker, nowMillis);
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        behaviorService.clearRecentDamageTakenRecords(unit);
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        behaviorService.clearSkillSyncState(unit);
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        behaviorService.gainExperience(unit, amount);
    }

    @Override
    public void levelUp(GameUnit unit) {
        behaviorService.levelUp(unit);
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        behaviorService.gainGold(unit, amount);
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        return behaviorService.spendGold(unit, amount);
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        behaviorService.applyBuyRebornSuccess(unit, cost);
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        behaviorService.addKillNPC(unit);
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        behaviorService.addKillStreak(unit);
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        behaviorService.resetKillStreak(unit);
    }

    @Override
    public void addAssist(GameUnit unit) {
        behaviorService.addAssist(unit);
    }

    @Override
    public void selectHero(GameUnit unit) {
        behaviorService.selectHero(unit);
    }

    @Override
    public void completeLoading(GameUnit unit) {
        behaviorService.completeLoading(unit);
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        return behaviorService.calculateBattlePower(unit);
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        behaviorService.reviveHero(unit, healthPercent);
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        behaviorService.clearGoodsSlot(unit, pos);
    }

    @Override
    public void bindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId, long uniqueId) {
        behaviorService.bindGoodsPassiveUniqueId(unit, passiveSkillId, uniqueId);
    }

    @Override
    public long unbindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId) {
        return behaviorService.unbindGoodsPassiveUniqueId(unit, passiveSkillId);
    }

    @Override
    public void resetGoodsStateAt(GameUnit unit, int pos) {
        behaviorService.resetGoodsStateAt(unit, pos);
    }

    @Override
    public void swapGoodsSlots(GameUnit unit, int fromPos, int toPos) {
        behaviorService.swapGoodsSlots(unit, fromPos, toPos);
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        behaviorService.resetFuryOnEnterBattle(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        return behaviorService.tryEnterFuryRunState(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        return behaviorService.tryEnterFuryRunState(unit, currentTime);
    }

    @Override
    public boolean checkFuryRunTimeout(GameUnit unit, long currentTime) {
        return behaviorService.checkFuryRunTimeout(unit, currentTime);
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        behaviorService.demoteRobotAi(unit);
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        return behaviorService.ensureRobotAi(unit);
    }

    @Override
    public void clearHoldNpcState(GameUnit unit) {
        behaviorService.clearHoldNpcState(unit);
    }

    @Override
    public void applyOccupyPathMoveIfNeeded(GameUnit unit) {
        behaviorService.applyOccupyPathMoveIfNeeded(unit);
    }

    @Override
    public void onDeath(GameUnit unit) {
        behaviorService.onDeath(unit);
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        return behaviorService.resolveAiKind(unit);
    }

    @Override
    public void enableAI(GameUnit unit) {
        behaviorService.enableAI(unit);
    }

    @Override
    public void disableAI(GameUnit unit) {
        behaviorService.disableAI(unit);
    }

    @Override
    public int classifyHurtSourceType(GameUnit attacker) {
        return behaviorService.classifyHurtSourceType(attacker);
    }

    @Override
    public int sumDamageTakenForRobotAi(GameUnit unit, long windowMs, int sourceFilter, long nowMillis) {
        return behaviorService.sumDamageTakenForRobotAi(unit, windowMs, sourceFilter, nowMillis);
    }

    @Override
    public Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(GameUnit unit, long windowMs, long nowMillis) {
        return behaviorService.getRecentHeroAttackerObjGuidsForRobotAi(unit, windowMs, nowMillis);
    }

    @Override
    public Set<Long> getRecentAttackerObjGuidsForAssist(GameUnit unit, long windowMs, long nowMillis) {
        return behaviorService.getRecentAttackerObjGuidsForAssist(unit, windowMs, nowMillis);
    }
}
