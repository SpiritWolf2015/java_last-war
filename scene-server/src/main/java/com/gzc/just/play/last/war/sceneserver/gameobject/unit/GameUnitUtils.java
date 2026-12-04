package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleModelConsts;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMathUtils;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillStateUtils;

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

    /** 设置MoveHolder，按迁出前语义写入。 */
    public static void setMoveHolder(GameUnit unit, MoveHolder moveHolder) {
        movementOf(unit).moveHolder = moveHolder;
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
        return applyPositionOffset(GameObjectUtils.getPosition(unit), unit.getEmitPosOffsetOverride());
    }

    /** getOnHitPosition，按迁出前语义委托 POJO 方法。 */
    public static Position getOnHitPosition(GameUnit unit) {
        return applyPositionOffset(GameObjectUtils.getPosition(unit), unit.getOnHitPosOffsetOverride());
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
        unit.setCurrentTarget(target);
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

    /** 读取getMoveHolder，按迁出前语义委托 POJO 方法。 */
    public static MoveHolder getMoveHolder(GameUnit unit) {
        return movementOf(unit).moveHolder;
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
        return state != null && SkillStateUtils.isRunning(state);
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
        return BattleMathUtils.truncToInt(unit.getLifeSteal());
    }

    /** 读取getSpellVampPermilleInt，按迁出前语义委托 POJO 方法。 */
    public static int getSpellVampPermilleInt(GameUnit unit) {
        return BattleMathUtils.truncToInt(unit.getSpellVamp());
    }

    /** 读取isInvisibleForSight，按迁出前语义委托 POJO 方法。 */
    public static boolean isInvisibleForSight(GameUnit unit) {
        return unit.getSightInvisibleCounter() > 0 || hasBuffType(unit, BuffType.STEALTH);
    }

    /** 读取getDirectionAngle，按迁出前语义委托 POJO 方法。 */
    public static float getDirectionAngle(GameUnit unit) {
        Vector3 dir = GameObjectUtils.getDirection(unit);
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
        BattleMovementAccess session = unit == null ? null : unit.getMovementAccess();
        if (session == null && unit != null) {
            session = unit.getBattleSession();
        }
        return session != null ? session : new BattleUnitMovementService();
    }

    /** 读取getBehaviorAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleUnitBehaviorAccess getBehaviorAccess(GameUnit unit) {
        BattleUnitBehaviorAccess session = unit == null ? null : unit.getBehaviorAccess();
        if (session == null && unit != null) {
            session = unit.getBattleSession();
        }
        return session != null ? session : new BattleUnitBehaviorService();
    }

    /** 读取getCombatAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleCombatAccess getCombatAccess(GameUnit unit) {
        BattleCombatAccess session = unit == null ? null : unit.getCombatAccess();
        if (session == null && unit != null) {
            session = unit.getBattleSession();
        }
        return session != null ? session : new BattleUnitCombatService();
    }

    // ====== 按能力域取用战斗上下文（阶段 C 4.1c' A-2 typed getter 层） ======

    /** 单位只读查询能力：按 objguid 取单位与单位组件。 */
    public static BattleUnitLookup getUnitLookup(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleUnitLookup direct = unit.getUnitLookup();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 单位与空间落点能力：ResetPos、导航与单位注册。 */
    public static BattleUnitSpaceLookup getUnitSpace(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleUnitSpaceLookup direct = unit.getUnitSpace();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 战斗消息入站能力。 */
    public static BattleMessageGateway getMessageGateway(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleMessageGateway direct = unit.getMessageGateway();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 玩家意图查询能力。 */
    public static BattlePlayerIntentLookup getPlayerIntent(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattlePlayerIntentLookup direct = unit.getPlayerIntent();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 战斗运行态与随机源能力。 */
    public static BattleIdentityAccess getIdentity(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleIdentityAccess direct = unit.getIdentity();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 进程级配置查询能力。 */
    public static BattleConfigLookup getConfigLookup(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleConfigLookup direct = unit.getConfigLookup();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 机器人技能态容器能力。 */
    public static BattleRobotSkillMemoryAccess getRobotSkillMemory(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleRobotSkillMemoryAccess direct = unit.getRobotSkillMemory();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 效果链与被动管理能力。 */
    public static BattleEffectChainAccess getEffectChain(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleEffectChainAccess direct = unit.getEffectChain();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 单位生命周期能力：复活与重生。 */
    public static BattleLifecycleAccess getLifecycle(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleLifecycleAccess direct = unit.getLifecycle();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 战斗通知能力。 */
    public static BattleNotifyGateway getNotifyGateway(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleNotifyGateway direct = unit.getNotifyGateway();
        return direct != null ? direct : unit.getBattleSession();
    }

    /** 出站广播能力。 */
    public static BattleOutboundGateway getOutbound(GameUnit unit) {
        if (unit == null) {
            return null;
        }
        BattleOutboundGateway direct = unit.getOutbound();
        return direct != null ? direct : unit.getBattleSession();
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
        return state != null && SkillStateUtils.isRunning(state);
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
        BuffManagerAccess manager = unit.getBuffManager();
        return manager != null && manager.hasBuffType(buffType);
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
        if (state == null || !SkillStateUtils.isRunning(state)) {
            unit.setSkillSyncState(SkillState.FREE);
            unit.setSkillSyncSkillId(0);
            unit.setSkillSyncTargetGuid(0);
            return;
        }
        unit.setSkillSyncState(state);
        unit.setSkillSyncSkillId(Math.max(0, skillId));
        unit.setSkillSyncTargetGuid(Math.max(0, targetGuid));
    }
}
