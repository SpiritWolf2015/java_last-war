package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleModelConsts;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 游戏单位就近业务服务：承接 {@link GameUnit} 贫血化过程迁出的事件派发与数值归一化逻辑。
 *
 * <p>D2a 首个子批把 {@code D1_ALLOWED_METHODS} 登记的 8 项（7 个 notify 与
 * {@code normalizePermille}）从 pojo 迁到本服务；其余方法按后续子批推进。
 * 服务无状态、不持有战斗运行态，方法经参数显式接收单位实例，逻辑与迁出前逐字一致。
 */
public final class GameUnitUtils {

    private GameUnitUtils() {
    }

    /** 战斗单位日志，供迁出的 setTarget 调用。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(GameUnitUtils.class);

    /** 派发受击事件，由 battle/combat 的 service 调用。 */
    public static void notifyDamageTaken(GameUnit unit, int damage) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onDamageTaken(unit, damage);
        }
    }

    /** 派发治疗事件，由 battle/combat 的 service 调用。 */
    public static void notifyHealthRestored(GameUnit unit, int amount) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onHealthRestored(unit, amount);
        }
    }

    /** 派发魔力变化事件，由 battle/combat 的 service 调用。 */
    public static void notifyManaRestored(GameUnit unit, int amount) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onManaRestored(unit, amount);
        }
    }

    /** 派发死亡事件，由 battle/combat 的 service 调用。 */
    public static void notifyDead(GameUnit unit, GameUnit killer) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onDead(unit, killer);
        }
    }

    /** 派发复活事件，由 battle/combat 的 service 调用。 */
    public static void notifyRevived(GameUnit unit) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onRevived(unit);
        }
    }

    /** 派发移动事件，由 battle/move 的 service 调用。 */
    public static void notifyMoved(GameUnit unit) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onMoved(unit);
        }
    }

    /** 派发击杀成就事件，由 battle/combat 的 service 调用。 */
    public static void notifyKillAchieved(GameUnit unit, GameUnit victim) {
        for (GameUnitListener listener : unit.getListeners()) {
            listener.onKillAchieved(unit, victim);
        }
    }

    /** 设置PersonalCp，按迁出前语义做边界约束。 */
    public static void setPersonalCp(GameUnit unit, int personalCp) {
        unit.setPersonalCp(Math.max(0, personalCp));
    }

    /** 设置TeamCp，按迁出前语义做边界约束。 */
    public static void setTeamCp(GameUnit unit, int teamCp) {
        unit.setTeamCp(Math.max(0, teamCp));
    }

    /** 设置HealthRecoverDelay，按迁出前语义做边界约束。 */
    public static void setHealthRecoverDelay(GameUnit unit, long healthRecoverDelay) {
        unit.setHealthRecoverDelay(Math.max(0, healthRecoverDelay));
    }

    /** 设置ManaRecoverDelay，按迁出前语义做边界约束。 */
    public static void setManaRecoverDelay(GameUnit unit, long manaRecoverDelay) {
        unit.setManaRecoverDelay(Math.max(0, manaRecoverDelay));
    }

    /** 设置AttackDist，按迁出前语义做边界约束。 */
    public static void setAttackDist(GameUnit unit, int attackDist) {
        unit.setAttackDist(Math.max(0, attackDist));
    }

    /** 设置CurrentAttackerObjGuid，按迁出前语义做边界约束。 */
    public static void setCurrentAttackerObjGuid(GameUnit unit, long currentAttackerObjGuid) {
        unit.setCurrentAttackerObjGuid(Math.max(0, currentAttackerObjGuid));
    }

    /** 设置CurrentEnemyObjGuid，按迁出前语义做边界约束。 */
    public static void setCurrentEnemyObjGuid(GameUnit unit, long currentEnemyObjGuid) {
        unit.setCurrentEnemyObjGuid(Math.max(0, currentEnemyObjGuid));
    }

    /** 设置CooldownReducePermille，按迁出前语义做边界约束。 */
    public static void setCooldownReducePermille(GameUnit unit, int cooldownReducePermille) {
        unit.setCooldownReducePermille(Math.max(0, Math.min(1000, cooldownReducePermille)));
    }

    /** 设置CritDamage，按迁出前语义做边界约束。 */
    public static void setCritDamage(GameUnit unit, int critDamage) {
        unit.setCritDamage(Math.max(0, critDamage));
    }

    /** 设置ArmorPenetration，按迁出前语义做边界约束。 */
    public static void setArmorPenetration(GameUnit unit, int armorPenetration) {
        unit.setArmorPenetration(Math.max(0, armorPenetration));
    }

    /** 设置MagicPenetration，按迁出前语义做边界约束。 */
    public static void setMagicPenetration(GameUnit unit, int magicPenetration) {
        unit.setMagicPenetration(Math.max(0, magicPenetration));
    }

    /** 设置ArmorPenetrationPercentPermille，按迁出前语义做边界约束。 */
    public static void setArmorPenetrationPercentPermille(GameUnit unit, int armorPenetrationPercentPermille) {
        unit.setArmorPenetrationPercentPermille(Math.max(0, Math.min(1000, armorPenetrationPercentPermille)));
    }

    /** 设置MagicPenetrationPercentPermille，按迁出前语义做边界约束。 */
    public static void setMagicPenetrationPercentPermille(GameUnit unit, int magicPenetrationPercentPermille) {
        unit.setMagicPenetrationPercentPermille(Math.max(0, Math.min(1000, magicPenetrationPercentPermille)));
    }

    /** 设置DamageReduceRate，按迁出前语义做边界约束。 */
    public static void setDamageReduceRate(GameUnit unit, int damageReduceRate) {
        unit.setDamageReduceRate(Math.max(0, Math.min(10000, damageReduceRate)));
    }

    /** 设置PhysicalDamageReduceNum，按迁出前语义做边界约束。 */
    public static void setPhysicalDamageReduceNum(GameUnit unit, int physicalDamageReduceNum) {
        unit.setPhysicalDamageReduceNum(Math.max(0, physicalDamageReduceNum));
    }

    /** 设置PhysicalDamageReduceRate，按迁出前语义做边界约束。 */
    public static void setPhysicalDamageReduceRate(GameUnit unit, int physicalDamageReduceRate) {
        unit.setPhysicalDamageReduceRate(Math.max(0, Math.min(10000, physicalDamageReduceRate)));
    }

    /** 设置MagicDamageReduceNum，按迁出前语义做边界约束。 */
    public static void setMagicDamageReduceNum(GameUnit unit, int magicDamageReduceNum) {
        unit.setMagicDamageReduceNum(Math.max(0, magicDamageReduceNum));
    }

    /** 设置MagicDamageReduceRate，按迁出前语义做边界约束。 */
    public static void setMagicDamageReduceRate(GameUnit unit, int magicDamageReduceRate) {
        unit.setMagicDamageReduceRate(Math.max(0, Math.min(10000, magicDamageReduceRate)));
    }

    /** 设置TrueDamageReduceNum，按迁出前语义做边界约束。 */
    public static void setTrueDamageReduceNum(GameUnit unit, int trueDamageReduceNum) {
        unit.setTrueDamageReduceNum(Math.max(0, trueDamageReduceNum));
    }

    /** 设置TrueDamageReduceRate，按迁出前语义做边界约束。 */
    public static void setTrueDamageReduceRate(GameUnit unit, int trueDamageReduceRate) {
        unit.setTrueDamageReduceRate(Math.max(0, Math.min(10000, trueDamageReduceRate)));
    }

    /** 设置SightInvisibleCounter，按迁出前语义做边界约束。 */
    public static void setSightInvisibleCounter(GameUnit unit, int sightInvisibleCounter) {
        unit.setSightInvisibleCounter(Math.max(0, sightInvisibleCounter));
    }

    /** 设置SightRevealCounter，按迁出前语义做边界约束。 */
    public static void setSightRevealCounter(GameUnit unit, int sightRevealCounter) {
        unit.setSightRevealCounter(Math.max(0, sightRevealCounter));
    }

    /** 设置Speed，按迁出前语义写入。 */
    public static void setSpeed(GameUnit unit, double speed) {
        movementOf(unit).speed = speed;
    }

    /** 设置Moving，按迁出前语义写入。 */
    public static void setMoving(GameUnit unit, boolean moving) {
        movementOf(unit).moving = moving;
    }

    /** 设置MoveSpeed，按迁出前语义写入。 */
    public static void setMoveSpeed(GameUnit unit, double moveSpeed) {
        movementOf(unit).moveSpeed = moveSpeed;
    }

    /** 设置MoveMode，按迁出前语义写入。 */
    public static void setMoveMode(GameUnit unit, MoveMode moveMode) {
        movementOf(unit).moveMode = moveMode;
    }

    /** 设置HasMoveTarget，按迁出前语义写入。 */
    public static void setHasMoveTarget(GameUnit unit, boolean hasMoveTarget) {
        movementOf(unit).hasMoveTarget = hasMoveTarget;
    }

    /** 设置ForceMoveEndTimeMillis，按迁出前语义写入。 */
    public static void setForceMoveEndTimeMillis(GameUnit unit, long forceMoveEndTimeMillis) {
        movementOf(unit).forceMoveEndTimeMillis = forceMoveEndTimeMillis;
    }

    /** 设置ForceMoveSpeed，按迁出前语义写入。 */
    public static void setForceMoveSpeed(GameUnit unit, double forceMoveSpeed) {
        movementOf(unit).forceMoveSpeed = forceMoveSpeed;
    }

    /** 设置ForceMoveImpact，按迁出前语义写入。 */
    public static void setForceMoveImpact(GameUnit unit, boolean forceMoveImpact) {
        movementOf(unit).forceMoveImpact = forceMoveImpact;
    }

    /** 设置MovePath，按迁出前语义写入。 */
    public static void setMovePath(GameUnit unit, java.util.List<WorldPoint> movePath) {
        movementOf(unit).movePath = movePath;
    }

    /** 设置MovePathIndex，按迁出前语义写入。 */
    public static void setMovePathIndex(GameUnit unit, int movePathIndex) {
        movementOf(unit).movePathIndex = movePathIndex;
    }

    /** 设置ForceMoveEffectId，按迁出前语义写入。 */
    public static void setForceMoveEffectId(GameUnit unit, int forceMoveEffectId) {
        movementOf(unit).forceMoveEffectId = forceMoveEffectId;
    }

    /** 设置ForceMoveAppliedControl，按迁出前语义写入。 */
    public static void setForceMoveAppliedControl(GameUnit unit, boolean forceMoveAppliedControl) {
        movementOf(unit).forceMoveAppliedControl = forceMoveAppliedControl;
    }

    /** 设置LastPathFailStartTimeMillis，按迁出前语义写入。 */
    public static void setLastPathFailStartTimeMillis(GameUnit unit, long lastPathFailStartTimeMillis) {
        movementOf(unit).lastPathFailStartTimeMillis = lastPathFailStartTimeMillis;
    }

    /** 设置NavMap，按迁出前语义写入。 */
    public static void setNavMap(GameUnit unit, GridNavMap navMap) {
        movementOf(unit).navMap = navMap;
    }

    /** 设置CriticalRate，按迁出前语义写入。 */
    public static void setCriticalRate(GameUnit unit, double criticalRate) {
        double v = Math.max(0.0, Math.min(1.0, criticalRate));
        unit.setCriticalRate(v);
        unit.setCritRate((int) Math.round(v * 10000.0));
    }

    /** 设置CritRate，按迁出前语义写入。 */
    public static void setCritRate(GameUnit unit, int critRate) {
        int v = Math.max(0, Math.min(10000, critRate));
        unit.setCritRate(v);
        unit.setCriticalRate(v / 10000.0);
    }

    /** 设置Stunned 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setStunned(GameUnit unit, boolean stunned, long endTime) {
        unit.setStunned(stunned);
        unit.setStunEndTime(endTime);
    }

    /** 设置Silenced 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setSilenced(GameUnit unit, boolean silenced, long endTime) {
        unit.setSilenced(silenced);
        unit.setSilenceEndTime(endTime);
    }

    /** 设置Rooted 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setRooted(GameUnit unit, boolean rooted, long endTime) {
        unit.setRooted(rooted);
        unit.setRootEndTime(endTime);
    }

    /** 设置Blinded 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setBlinded(GameUnit unit, boolean blinded, long endTime) {
        unit.setBlinded(blinded);
        unit.setBlindEndTime(endTime);
    }

    /** 设置Disarmed 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setDisarmed(GameUnit unit, boolean disarmed, long endTime) {
        unit.setDisarmed(disarmed);
        unit.setDisarmEndTime(endTime);
    }

    /** 归一化偏移向量：null 兜底为零向量并复制值，供位置派生使用。 */
    public static Vector3 sanitizeOffset(Vector3 offset) {
        if (offset == null) {
            return Vector3.ZERO;
        }
        return new Vector3(offset.getX(), offset.getY(), offset.getZ());
    }

    /** 将偏移叠加到基准坐标：基准为 null 时返回 null。 */
    public static Position applyPositionOffset(Position basePos, Vector3 offset) {
        if (basePos == null) {
            return null;
        }
        Vector3 safeOffset = sanitizeOffset(offset);
        return new Position(
            basePos.getX() + safeOffset.getX(),
            basePos.getY() + safeOffset.getY(),
            basePos.getZ() + safeOffset.getZ());
    }

    /** setEmitPosOffset，按迁出前语义委托 POJO 方法。 */
    public static void setEmitPosOffset(GameUnit unit, Vector3 emitPosOffset) {
        unit.setEmitPosOffsetOverride(sanitizeOffset(emitPosOffset));
    }

    /** setOnHitPosOffset，按迁出前语义委托 POJO 方法。 */
    public static void setOnHitPosOffset(GameUnit unit, Vector3 onHitPosOffset) {
        unit.setOnHitPosOffsetOverride(sanitizeOffset(onHitPosOffset));
    }

    /** getEmitPosition，按迁出前语义委托 POJO 方法。 */
    public static Position getEmitPosition(GameUnit unit) {
        return applyPositionOffset(new GameObjectService().getPosition(unit), unit.getEmitPosOffsetOverride());
    }

    /** getOnHitPosition，按迁出前语义委托 POJO 方法。 */
    public static Position getOnHitPosition(GameUnit unit) {
        return applyPositionOffset(new GameObjectService().getPosition(unit), unit.getOnHitPosOffsetOverride());
    }

    /** setLifeSteal，按迁出前语义委托 POJO 方法。 */
    public static void setLifeSteal(GameUnit unit, float lifeSteal) {
        unit.setLifeSteal(normalizePermille(lifeSteal));
    }

    /** setSpellVamp，按迁出前语义委托 POJO 方法。 */
    public static void setSpellVamp(GameUnit unit, float spellVamp) {
        unit.setSpellVamp(normalizePermille(spellVamp));
    }

    /** setUnderControl，按迁出前语义委托 POJO 方法。 */
    public static void setUnderControl(GameUnit unit, boolean underControl) {
        UnitMovementState movement = movementOf(unit);
        if (!underControl && movement.underControl
            && movement.moveMode == MoveMode.FORCE && movement.forceMoveAppliedControl) {
            getMovementAccess(unit).stopMove(unit, false);
        }
        movement.underControl = underControl;
    }

    /** setSummonTotalLife，按迁出前语义委托 POJO 方法。 */
    public static void setSummonTotalLife(GameUnit unit, int totalLifeTimeMs, long nowMillis) {
        int life = Math.max(0, totalLifeTimeMs);
        unit.setSummonTotalLifeTimeMs(life);
        if (life <= 0) {
            unit.setSummonExpireAtMillis(0);
            return;
        }
        unit.setSummonExpireAtMillis(nowMillis + (long) life);
    }

    /** updateShieldState，按迁出前语义委托 POJO 方法。 */
    public static void updateShieldState(GameUnit unit, long currentTimeMillis) {
        int shield = unit.getShieldValue();
        if (shield <= 0) {
            unit.setShieldValue(0);
            unit.setShieldExpireTimeMillis(0);
            return;
        }
        long expire = unit.getShieldExpireTimeMillis();
        if (expire > 0 && expire != Long.MAX_VALUE && currentTimeMillis >= expire) {
            unit.setShieldValue(0);
            unit.setShieldExpireTimeMillis(0);
        }
    }

    /** setTarget，按迁出前语义委托 POJO 方法。 */
    public static void setTarget(GameUnit unit, GameUnit target) {
        updateCurrentTargetObjGuid(unit, target == null ? 0L : target.getObjectId());
        if (target != null) {
            LOGGER.debug("Unit {} set target to {}", unit.getObjectId(), target.getObjectId());
        } else {
            LOGGER.debug("Unit {} cleared target", unit.getObjectId());
        }
    }

    /** addListener，按迁出前语义委托 POJO 方法。 */
    public static void addListener(GameUnit unit, GameUnitListener listener) {
        if (listener != null && !unit.getListeners().contains(listener)) {
            unit.getListeners().add(listener);
        }
    }

    /** 读取getSpeed，按迁出前语义委托 POJO 方法。 */
    public static double getSpeed(GameUnit unit) {
        return movementOf(unit).speed;
    }

    /** 读取isUnderControl，按迁出前语义委托 POJO 方法。 */
    public static boolean isUnderControl(GameUnit unit) {
        return movementOf(unit).underControl;
    }

    /** 读取isMoving，按迁出前语义委托 POJO 方法。 */
    public static boolean isMoving(GameUnit unit) {
        return movementOf(unit).moving;
    }

    /** 读取getMoveSpeed，按迁出前语义委托 POJO 方法。 */
    public static double getMoveSpeed(GameUnit unit) {
        return movementOf(unit).moveSpeed;
    }

    /** 读取getMoveMode，按迁出前语义委托 POJO 方法。 */
    public static MoveMode getMoveMode(GameUnit unit) {
        return movementOf(unit).moveMode;
    }

    /** 读取isForceMoveImpact，按迁出前语义委托 POJO 方法。 */
    public static boolean isForceMoveImpact(GameUnit unit) {
        return movementOf(unit).forceMoveImpact;
    }

    /** 读取getForceMoveEffectId，按迁出前语义委托 POJO 方法。 */
    public static int getForceMoveEffectId(GameUnit unit) {
        return movementOf(unit).forceMoveEffectId;
    }

    /** 读取isForceMoveAppliedControl，按迁出前语义委托 POJO 方法。 */
    public static boolean isForceMoveAppliedControl(GameUnit unit) {
        return movementOf(unit).forceMoveAppliedControl;
    }

    /** 读取getNavMap，按迁出前语义委托 POJO 方法。 */
    public static GridNavMap getNavMap(GameUnit unit) {
        return movementOf(unit).navMap;
    }

    /** 读取getCollisionRadius，按迁出前语义委托 POJO 方法。 */
    public static double getCollisionRadius(GameUnit unit) {
        double v = unit.getCollisionRadiusOverride();
        return Double.isNaN(v) ? UnitConsts.DEFAULT_UNIT_RADIUS : v;
    }

    /** 读取getSummonRestLifeTimeMs，按迁出前语义委托 POJO 方法。 */
    public static int getSummonRestLifeTimeMs(GameUnit unit, long nowMillis) {
        long expire = unit.getSummonExpireAtMillis();
        if (expire <= 0) {
            return 0;
        }
        long rest = expire - nowMillis;
        if (rest <= 0) {
            return 0;
        }
        return rest > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) rest;
    }

    /** 读取isInSkillSyncState，按迁出前语义委托 POJO 方法。 */
    public static boolean isInSkillSyncState(GameUnit unit) {
        SkillState state = unit.getSkillSyncState();
        return state != null && new SkillStateService().isRunning(state);
    }

    /** 读取getAttribute，按迁出前语义委托 POJO 方法。 */
    public static double getAttribute(GameUnit unit, AttributeType type) {
        if (type == null) {
            return 0;
        }
        if (type == AttributeType.ATTACK) {
            return unit.getAttack();
        }
        if (type == AttributeType.DEFENSE) {
            return unit.getDefense();
        }
        if (type == AttributeType.SPEED) {
            return movementOf(unit).speed;
        }
        if (type == AttributeType.MAX_HEALTH) {
            return unit.getMaxHealth();
        }
        if (type == AttributeType.CURRENT_HEALTH) {
            return unit.getCurrentHealth();
        }
        if (type == AttributeType.HEALTH_RECOVER_RATE) {
            return unit.getHealthRecoverRate();
        }
        if (type == AttributeType.HEALTH_RECOVER_DELAY) {
            return unit.getHealthRecoverDelay();
        }
        if (type == AttributeType.MAX_MANA) {
            return unit.getMaxMana();
        }
        if (type == AttributeType.CURRENT_MANA) {
            return unit.getCurrentMana();
        }
        if (type == AttributeType.MANA_RECOVER_RATE) {
            return unit.getManaRecoverRate();
        }
        if (type == AttributeType.MANA_RECOVER_DELAY) {
            return unit.getManaRecoverDelay();
        }
        if (type == AttributeType.CRITICAL_RATE) {
            return unit.getCriticalRate();
        }
        if (type == AttributeType.CRITICAL_DAMAGE) {
            return unit.getCritDamage();
        }
        if (type == AttributeType.DODGE_RATE) {
            return unit.getDodgeRate();
        }
        if (type == AttributeType.DAMAGE_REDUCE_RATE) {
            return unit.getDamageReduceRate();
        }
        if (type == AttributeType.ARMOR_PENETRATION) {
            return unit.getArmorPenetration();
        }
        return 0;
    }

    /** 读取getLifeStealPermilleInt，按迁出前语义委托 POJO 方法。 */
    public static int getLifeStealPermilleInt(GameUnit unit) {
        return new BattleMathService().truncToInt(unit.getLifeSteal());
    }

    /** 读取getSpellVampPermilleInt，按迁出前语义委托 POJO 方法。 */
    public static int getSpellVampPermilleInt(GameUnit unit) {
        return new BattleMathService().truncToInt(unit.getSpellVamp());
    }

    /** 读取isInvisibleForSight，按迁出前语义委托 POJO 方法。 */
    public static boolean isInvisibleForSight(GameUnit unit) {
        return unit.getSightInvisibleCounter() > 0 || hasBuffType(unit, BuffType.STEALTH);
    }

    /** 读取getDirectionAngle，按迁出前语义委托 POJO 方法。 */
    public static float getDirectionAngle(GameUnit unit) {
        Vector3 dir = new GameObjectService().getDirection(unit);
        if (dir == null) {
            return 0.0f;
        }
        return (float) Math.atan2(dir.z, dir.x);
    }

    /** 读取getX，按迁出前语义委托 POJO 方法。 */
    public static float getX(GameUnit unit) {
        return (float) unit.getPosX();
    }

    /** 读取getY，按迁出前语义委托 POJO 方法。 */
    public static float getY(GameUnit unit) {
        return (float) unit.getPosY();
    }

    /** 读取getZ，按迁出前语义委托 POJO 方法。 */
    public static float getZ(GameUnit unit) {
        return (float) unit.getPosZ();
    }

    /** 读取getMovementAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleMovementAccess getMovementAccess(GameUnit unit) {
        BattleMovementAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : new BattleUnitMovementService(new UnitCapabilityProvider());
    }

    /** 读取getBehaviorAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleUnitBehaviorAccess getBehaviorAccess(GameUnit unit) {
        BattleUnitBehaviorAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : new BattleUnitBehaviorService();
    }

    /** 读取getCombatAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleCombatAccess getCombatAccess(GameUnit unit) {
        BattleCombatAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : new BattleUnitCombatService(new UnitCapabilityProvider());
    }

    // ====== 按能力域取用战斗上下文（阶段 C 4.1c' A-2 typed getter 层） ======

    /** 单位只读查询能力：按 objguid 取单位与单位组件。 */
    public static BattleUnitLookup getUnitLookup(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 单位与空间落点能力：ResetPos、导航与单位注册。 */
    public static BattleUnitSpaceLookup getUnitSpace(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 战斗消息入站能力。 */
    public static BattleMessageGateway getMessageGateway(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 玩家意图查询能力。 */
    public static BattlePlayerIntentLookup getPlayerIntent(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 战斗运行态与随机源能力。 */
    public static BattleIdentityAccess getIdentity(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 进程级配置查询能力。 */
    public static BattleConfigLookup getConfigLookup(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 机器人技能态容器能力。 */
    public static BattleRobotSkillMemoryAccess getRobotSkillMemory(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 效果链与被动管理能力。 */
    public static BattleEffectChainAccess getEffectChain(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 战斗通知能力。 */
    public static BattleNotifyGateway getNotifyGateway(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    /** 解析本场能力域提供者，供就近业务入口复用。 */
    public static UnitCapabilityProvider capabilityOf(GameUnit unit) {
        BattleEffectChainAccess chain = getEffectChain(unit);
        return chain == null ? null : chain.capabilityProvider();
    }

    /** 读取单位 BUFF 管理器。 */
    public static BuffManagerAccess getBuffManager(GameUnit unit) {
        UnitCapabilityProvider provider = capabilityOf(unit);
        return provider != null ? provider.getBuffManager(unit) : null;
    }

    /** 读取通用 NPC AI 句柄。 */
    public static AiBehaviorAccess getAiController(GameUnit unit) {
        UnitCapabilityProvider provider = capabilityOf(unit);
        return provider != null ? provider.getAiController(unit) : null;
    }

    /** 写入通用 NPC AI 句柄。 */
    public static void setAiController(GameUnit unit, AiBehaviorAccess controller) {
        UnitCapabilityProvider provider = capabilityOf(unit);
        if (provider != null) {
            provider.setAiController(unit, controller);
        }
    }

    /** 读取isHero，按迁出前语义委托 POJO 方法。 */
    public static boolean isHero(GameUnit unit) {
        return unit.getObjectType() == GameObjectType.HERO;
    }

    /** 读取isNPC，按迁出前语义委托 POJO 方法。 */
    public static boolean isNPC(GameUnit unit) {
        GameObjectType type = unit.getObjectType();
        return type == GameObjectType.NPC || type == GameObjectType.MONSTER
            || type == GameObjectType.BUILDING || type == GameObjectType.SOLDIER;
    }

    /** 读取isSoldier，按迁出前语义委托 POJO 方法。 */
    public static boolean isSoldier(GameUnit unit) {
        return unit.getObjectType() == GameObjectType.SOLDIER;
    }

    /** 读取isCasting，按迁出前语义委托 POJO 方法。 */
    public static boolean isCasting(GameUnit unit) {
        SkillState state = unit.getSkillSyncState();
        return state != null && new SkillStateService().isRunning(state);
    }

    /** 读取移动运行态：取值为空时按默认值兜底，与 *Access 的 session 兜底同风格。 */
    private static UnitMovementState movementOf(GameUnit unit) {
        UnitMovementState movement = unit.getMovement();
        return movement != null ? movement : new UnitMovementState();
    }

    /** 读取getMovement，按迁出前语义委托 POJO 方法。 */
    public static UnitMovementState getMovement(GameUnit unit) {
        return unit.getMovement();
    }

    /** 读取getShieldValueRaw，按迁出前语义委托 POJO 方法。 */
    public static int getShieldValueRaw(GameUnit unit) {
        return unit.getShieldValue();
    }

    /** 读取hasBuffType，按迁出前语义委托 POJO 方法。 */
    public static boolean hasBuffType(GameUnit unit, BuffType buffType) {
        UnitCapabilityProvider provider = capabilityOf(unit);
        return provider != null && provider.getBuffManager(unit).hasBuffType(buffType);
    }

    /** 读取canAttemptPathFind，按迁出前语义委托 POJO 方法。 */
    public static boolean canAttemptPathFind(GameUnit unit, long nowMillis) {
        return (nowMillis - movementOf(unit).lastPathFailStartTimeMillis)
            >= BattleModelConsts.PATHFIND_FAIL_THROTTLE_MS;
    }

    /** 读取canRevealInvisibleForSight，按迁出前语义委托 POJO 方法。 */
    public static boolean canRevealInvisibleForSight(GameUnit unit) {
        return unit.getSightRevealCounter() > 0;
    }

    /** setCollisionRadius，按迁出前语义委托 POJO 方法。 */
    public static void setCollisionRadius(GameUnit unit, double collisionRadius) {
        unit.setCollisionRadiusOverride(collisionRadius);
    }

    /** setImpactType，按迁出前语义委托 POJO 方法。 */
    public static void setImpactType(GameUnit unit, ImpactType impactType) {
        unit.setImpactTypeOverride(impactType);
    }

    /** setImpactGroupId，按迁出前语义委托 POJO 方法。 */
    public static void setImpactGroupId(GameUnit unit, ImpactGroup impactGroup) {
        unit.setImpactGroupOverride(impactGroup);
    }

    /**
     * 归一化千分比数值：兼容 [0,1] 比例入参并截断到 [0,1000]。
     *
     * @param value 原始数值
     * @return 归一化后的千分比
     */
    public static float normalizePermille(float value) {
        float v = value;
        if (v <= 1.0f && v >= 0.0f) {
            v = v * 1000.0f;
        }
        if (v < 0.0f) {
            return 0.0f;
        }
        if (v > 1000.0f) {
            return 1000.0f;
        }
        return v;
    }

    /** 设置锁定目标 objguid，按迁出前语义做非正数清零。 */
    public static void setLockedTargetObjGuid(GameUnit unit, long targetObjGuid) {
        unit.setLockedTargetObjGuid(targetObjGuid > 0 ? targetObjGuid : 0L);
    }

    /** 更新技能态快照，按迁出前语义对齐 C++ SyncState 的三参赋值。 */
    public static void setSkillSyncState(GameUnit unit, SkillState state, int skillId, long targetGuid) {
        if (state == null || !new SkillStateService().isRunning(state)) {
            unit.setSkillSyncState(SkillState.FREE);
            unit.setSkillSyncSkillId(0);
            unit.setSkillSyncTargetGuid(0);
            return;
        }
        unit.setSkillSyncState(state);
        unit.setSkillSyncSkillId(Math.max(0, skillId));
        unit.setSkillSyncTargetGuid(Math.max(0, targetGuid));
    }

    /** 读取本场单位表（dao 层变更入口）；standalone 单位返回 null。 */
    public static UnitTable getUnitTable(GameUnit unit) {
        if (unit == null || unit.getBattleSession() == null) {
            return null;
        }
        return unit.getBattleSession().getUnitTable();
    }

    /** 具名更新 currentTargetObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentTargetObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentTargetObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentTargetObjGuid(value);
    }

    /** 具名更新 alive：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAlive(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAlive(unit.getObjectId(), value);
            return;
        }
        unit.setAlive(value);
    }

    /** 具名更新 armorPenetration：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateArmorPenetration(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateArmorPenetration(unit.getObjectId(), value);
            return;
        }
        unit.setArmorPenetration(value);
    }

    /** 具名更新 armorPenetrationPercentPermille：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateArmorPenetrationPercentPermille(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateArmorPenetrationPercentPermille(unit.getObjectId(), value);
            return;
        }
        unit.setArmorPenetrationPercentPermille(value);
    }

    /** 具名更新 attack：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAttack(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAttack(unit.getObjectId(), value);
            return;
        }
        unit.setAttack(value);
    }

    /** 具名更新 attackDist：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAttackDist(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAttackDist(unit.getObjectId(), value);
            return;
        }
        unit.setAttackDist(value);
    }

    /** 具名更新 attackSpeed：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateAttackSpeed(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateAttackSpeed(unit.getObjectId(), value);
            return;
        }
        unit.setAttackSpeed(value);
    }

    /** 具名更新 blinded：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateBlinded(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateBlinded(unit.getObjectId(), value);
            return;
        }
        unit.setBlinded(value);
    }

    /** 具名更新 cooldownReducePermille：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCooldownReducePermille(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCooldownReducePermille(unit.getObjectId(), value);
            return;
        }
        unit.setCooldownReducePermille(value);
    }

    /** 具名更新 critDamage：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCritDamage(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCritDamage(unit.getObjectId(), value);
            return;
        }
        unit.setCritDamage(value);
    }

    /** 具名更新 critRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCritRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCritRate(unit.getObjectId(), value);
            return;
        }
        unit.setCritRate(value);
    }

    /** 具名更新 criticalRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCriticalRate(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCriticalRate(unit.getObjectId(), value);
            return;
        }
        unit.setCriticalRate(value);
    }

    /** 具名更新 currentAttackerObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentAttackerObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentAttackerObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentAttackerObjGuid(value);
    }

    /** 具名更新 currentEnemyObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentEnemyObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentEnemyObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentEnemyObjGuid(value);
    }

    /** 具名更新 currentHealth：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentHealth(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentHealth(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentHealth(value);
    }

    /** 具名更新 currentMana：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateCurrentMana(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateCurrentMana(unit.getObjectId(), value);
            return;
        }
        unit.setCurrentMana(value);
    }

    /** 具名更新 damageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setDamageReduceRate(value);
    }

    /** 具名更新 dead：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDead(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDead(unit.getObjectId(), value);
            return;
        }
        unit.setDead(value);
    }

    /** 具名更新 deathCount：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDeathCount(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDeathCount(unit.getObjectId(), value);
            return;
        }
        unit.setDeathCount(value);
    }

    /** 具名更新 deathTime：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDeathTime(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDeathTime(unit.getObjectId(), value);
            return;
        }
        unit.setDeathTime(value);
    }

    /** 具名更新 defense：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDefense(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDefense(unit.getObjectId(), value);
            return;
        }
        unit.setDefense(value);
    }

    /** 具名更新 disarmed：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDisarmed(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDisarmed(unit.getObjectId(), value);
            return;
        }
        unit.setDisarmed(value);
    }

    /** 具名更新 dodgeRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateDodgeRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateDodgeRate(unit.getObjectId(), value);
            return;
        }
        unit.setDodgeRate(value);
    }

    /** 具名更新 healthRecoverAccumulator：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHealthRecoverAccumulator(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHealthRecoverAccumulator(unit.getObjectId(), value);
            return;
        }
        unit.setHealthRecoverAccumulator(value);
    }

    /** 具名更新 healthRecoverDelay：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHealthRecoverDelay(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHealthRecoverDelay(unit.getObjectId(), value);
            return;
        }
        unit.setHealthRecoverDelay(value);
    }

    /** 具名更新 healthRecoverRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHealthRecoverRate(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHealthRecoverRate(unit.getObjectId(), value);
            return;
        }
        unit.setHealthRecoverRate(value);
    }

    /** 具名更新 hurtRecordPos：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateHurtRecordPos(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateHurtRecordPos(unit.getObjectId(), value);
            return;
        }
        unit.setHurtRecordPos(value);
    }

    /** 具名更新 killCount：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateKillCount(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateKillCount(unit.getObjectId(), value);
            return;
        }
        unit.setKillCount(value);
    }

    /** 具名更新 lastDamageTakenTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastDamageTakenTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastDamageTakenTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setLastDamageTakenTimeMillis(value);
    }

    /** 具名更新 lastHealthRecoverTime：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastHealthRecoverTime(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastHealthRecoverTime(unit.getObjectId(), value);
            return;
        }
        unit.setLastHealthRecoverTime(value);
    }

    /** 具名更新 lastHpChangeReason：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastHpChangeReason(GameUnit unit, GSToGC.HPMPChangeReason value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastHpChangeReason(unit.getObjectId(), value);
            return;
        }
        unit.setLastHpChangeReason(value);
    }

    /** 具名更新 lastManaConsumeTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastManaConsumeTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastManaConsumeTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setLastManaConsumeTimeMillis(value);
    }

    /** 具名更新 lastManaRecoverTime：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastManaRecoverTime(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastManaRecoverTime(unit.getObjectId(), value);
            return;
        }
        unit.setLastManaRecoverTime(value);
    }

    /** 具名更新 lastMpChangeReason：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLastMpChangeReason(GameUnit unit, GSToGC.HPMPChangeReason value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLastMpChangeReason(unit.getObjectId(), value);
            return;
        }
        unit.setLastMpChangeReason(value);
    }

    /** 具名更新 lifeSteal：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLifeSteal(GameUnit unit, float value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLifeSteal(unit.getObjectId(), value);
            return;
        }
        unit.setLifeSteal(value);
    }

    /** 具名更新 lockedTargetObjGuid：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateLockedTargetObjGuid(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateLockedTargetObjGuid(unit.getObjectId(), value);
            return;
        }
        unit.setLockedTargetObjGuid(value);
    }

    /** 具名更新 magicAttack：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicAttack(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicAttack(unit.getObjectId(), value);
            return;
        }
        unit.setMagicAttack(value);
    }

    /** 具名更新 magicDamageReduceNum：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicDamageReduceNum(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicDamageReduceNum(unit.getObjectId(), value);
            return;
        }
        unit.setMagicDamageReduceNum(value);
    }

    /** 具名更新 magicDamageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setMagicDamageReduceRate(value);
    }

    /** 具名更新 magicDefense：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicDefense(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicDefense(unit.getObjectId(), value);
            return;
        }
        unit.setMagicDefense(value);
    }

    /** 具名更新 magicPenetration：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicPenetration(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicPenetration(unit.getObjectId(), value);
            return;
        }
        unit.setMagicPenetration(value);
    }

    /** 具名更新 magicPenetrationPercentPermille：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMagicPenetrationPercentPermille(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMagicPenetrationPercentPermille(unit.getObjectId(), value);
            return;
        }
        unit.setMagicPenetrationPercentPermille(value);
    }

    /** 具名更新 manaRecoverAccumulator：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateManaRecoverAccumulator(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateManaRecoverAccumulator(unit.getObjectId(), value);
            return;
        }
        unit.setManaRecoverAccumulator(value);
    }

    /** 具名更新 manaRecoverDelay：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateManaRecoverDelay(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateManaRecoverDelay(unit.getObjectId(), value);
            return;
        }
        unit.setManaRecoverDelay(value);
    }

    /** 具名更新 manaRecoverRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateManaRecoverRate(GameUnit unit, double value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateManaRecoverRate(unit.getObjectId(), value);
            return;
        }
        unit.setManaRecoverRate(value);
    }

    /** 具名更新 maxHealth：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMaxHealth(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMaxHealth(unit.getObjectId(), value);
            return;
        }
        unit.setMaxHealth(value);
    }

    /** 具名更新 maxMana：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateMaxMana(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateMaxMana(unit.getObjectId(), value);
            return;
        }
        unit.setMaxMana(value);
    }

    /** 具名更新 personalCp：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePersonalCp(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePersonalCp(unit.getObjectId(), value);
            return;
        }
        unit.setPersonalCp(value);
    }

    /** 具名更新 physicalAttack：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalAttack(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalAttack(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalAttack(value);
    }

    /** 具名更新 physicalDamageReduceNum：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalDamageReduceNum(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalDamageReduceNum(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalDamageReduceNum(value);
    }

    /** 具名更新 physicalDamageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalDamageReduceRate(value);
    }

    /** 具名更新 physicalDefense：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updatePhysicalDefense(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updatePhysicalDefense(unit.getObjectId(), value);
            return;
        }
        unit.setPhysicalDefense(value);
    }

    /** 具名更新 reliveEndTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateReliveEndTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateReliveEndTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setReliveEndTimeMillis(value);
    }

    /** 具名更新 reliving：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateReliving(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateReliving(unit.getObjectId(), value);
            return;
        }
        unit.setReliving(value);
    }

    /** 具名更新 rooted：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateRooted(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateRooted(unit.getObjectId(), value);
            return;
        }
        unit.setRooted(value);
    }

    /** 具名更新 shieldExpireTimeMillis：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateShieldExpireTimeMillis(GameUnit unit, long value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateShieldExpireTimeMillis(unit.getObjectId(), value);
            return;
        }
        unit.setShieldExpireTimeMillis(value);
    }

    /** 具名更新 shieldValue：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateShieldValue(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateShieldValue(unit.getObjectId(), value);
            return;
        }
        unit.setShieldValue(value);
    }

    /** 具名更新 silenced：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateSilenced(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateSilenced(unit.getObjectId(), value);
            return;
        }
        unit.setSilenced(value);
    }

    /** 具名更新 skillSyncState：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateSkillSyncState(GameUnit unit, SkillState value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateSkillSyncState(unit.getObjectId(), value);
            return;
        }
        unit.setSkillSyncState(value);
    }

    /** 具名更新 spellVamp：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateSpellVamp(GameUnit unit, float value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateSpellVamp(unit.getObjectId(), value);
            return;
        }
        unit.setSpellVamp(value);
    }

    /** 具名更新 stunned：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateStunned(GameUnit unit, boolean value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateStunned(unit.getObjectId(), value);
            return;
        }
        unit.setStunned(value);
    }

    /** 具名更新 teamCp：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTeamCp(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTeamCp(unit.getObjectId(), value);
            return;
        }
        unit.setTeamCp(value);
    }

    /** 具名更新 totalDamageReceived：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTotalDamageReceived(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTotalDamageReceived(unit.getObjectId(), value);
            return;
        }
        unit.setTotalDamageReceived(value);
    }

    /** 具名更新 trueDamageReduceNum：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTrueDamageReduceNum(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTrueDamageReduceNum(unit.getObjectId(), value);
            return;
        }
        unit.setTrueDamageReduceNum(value);
    }

    /** 具名更新 trueDamageReduceRate：有本场单位表时经 dao 变更入口，standalone 回退直接写。 */
    public static void updateTrueDamageReduceRate(GameUnit unit, int value) {
        UnitTable table = getUnitTable(unit);
        if (table != null && table.contains(unit.getObjectId())) {
            table.updateTrueDamageReduceRate(unit.getObjectId(), value);
            return;
        }
        unit.setTrueDamageReduceRate(value);
    }
}
