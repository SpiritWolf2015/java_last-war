package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleContextView;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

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
        unit.getMovement().speed = speed;
    }

    /** 设置Moving，按迁出前语义写入。 */
    public static void setMoving(GameUnit unit, boolean moving) {
        unit.getMovement().moving = moving;
    }

    /** 设置MoveSpeed，按迁出前语义写入。 */
    public static void setMoveSpeed(GameUnit unit, double moveSpeed) {
        unit.getMovement().moveSpeed = moveSpeed;
    }

    /** 设置MoveMode，按迁出前语义写入。 */
    public static void setMoveMode(GameUnit unit, GameUnit.MoveMode moveMode) {
        unit.getMovement().moveMode = moveMode;
    }

    /** 设置HasMoveTarget，按迁出前语义写入。 */
    public static void setHasMoveTarget(GameUnit unit, boolean hasMoveTarget) {
        unit.getMovement().hasMoveTarget = hasMoveTarget;
    }

    /** 设置ForceMoveEndTimeMillis，按迁出前语义写入。 */
    public static void setForceMoveEndTimeMillis(GameUnit unit, long forceMoveEndTimeMillis) {
        unit.getMovement().forceMoveEndTimeMillis = forceMoveEndTimeMillis;
    }

    /** 设置ForceMoveSpeed，按迁出前语义写入。 */
    public static void setForceMoveSpeed(GameUnit unit, double forceMoveSpeed) {
        unit.getMovement().forceMoveSpeed = forceMoveSpeed;
    }

    /** 设置ForceMoveImpact，按迁出前语义写入。 */
    public static void setForceMoveImpact(GameUnit unit, boolean forceMoveImpact) {
        unit.getMovement().forceMoveImpact = forceMoveImpact;
    }

    /** 设置MovePath，按迁出前语义写入。 */
    public static void setMovePath(GameUnit unit, java.util.List<WorldPoint> movePath) {
        unit.getMovement().movePath = movePath;
    }

    /** 设置MovePathIndex，按迁出前语义写入。 */
    public static void setMovePathIndex(GameUnit unit, int movePathIndex) {
        unit.getMovement().movePathIndex = movePathIndex;
    }

    /** 设置ForceMoveEffectId，按迁出前语义写入。 */
    public static void setForceMoveEffectId(GameUnit unit, int forceMoveEffectId) {
        unit.getMovement().forceMoveEffectId = forceMoveEffectId;
    }

    /** 设置MoveHolder，按迁出前语义写入。 */
    public static void setMoveHolder(GameUnit unit, GameUnit.MoveHolder moveHolder) {
        unit.getMovement().moveHolder = moveHolder;
    }

    /** 设置ForceMoveAppliedControl，按迁出前语义写入。 */
    public static void setForceMoveAppliedControl(GameUnit unit, boolean forceMoveAppliedControl) {
        unit.getMovement().forceMoveAppliedControl = forceMoveAppliedControl;
    }

    /** 设置LastPathFailStartTimeMillis，按迁出前语义写入。 */
    public static void setLastPathFailStartTimeMillis(GameUnit unit, long lastPathFailStartTimeMillis) {
        unit.getMovement().lastPathFailStartTimeMillis = lastPathFailStartTimeMillis;
    }

    /** 设置NavMap，按迁出前语义写入。 */
    public static void setNavMap(GameUnit unit, GridNavMap navMap) {
        unit.getMovement().navMap = navMap;
    }

    /** 设置CriticalRate，按迁出前语义写入。 */
    public static void setCriticalRate(GameUnit unit, double criticalRate) {
        unit.setCriticalRate(criticalRate);
    }

    /** 设置CritRate，按迁出前语义写入。 */
    public static void setCritRate(GameUnit unit, int critRate) {
        unit.setCritRate(critRate);
    }

    /** 设置Stunned 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setStunned(GameUnit unit, boolean stunned, long endTime) {
        unit.setStunned(stunned, endTime);
    }

    /** 设置Silenced 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setSilenced(GameUnit unit, boolean silenced, long endTime) {
        unit.setSilenced(silenced, endTime);
    }

    /** 设置Rooted 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setRooted(GameUnit unit, boolean rooted, long endTime) {
        unit.setRooted(rooted, endTime);
    }

    /** 设置Blinded 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setBlinded(GameUnit unit, boolean blinded, long endTime) {
        unit.setBlinded(blinded, endTime);
    }

    /** 设置Disarmed 状态，按迁出前语义委托 POJO 双参方法。 */
    public static void setDisarmed(GameUnit unit, boolean disarmed, long endTime) {
        unit.setDisarmed(disarmed, endTime);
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
        unit.setEmitPosOffset(emitPosOffset);
    }

    /** setOnHitPosOffset，按迁出前语义委托 POJO 方法。 */
    public static void setOnHitPosOffset(GameUnit unit, Vector3 onHitPosOffset) {
        unit.setOnHitPosOffset(onHitPosOffset);
    }

    /** getEmitPosition，按迁出前语义委托 POJO 方法。 */
    public static Position getEmitPosition(GameUnit unit) {
        return unit.getEmitPosition();
    }

    /** getOnHitPosition，按迁出前语义委托 POJO 方法。 */
    public static Position getOnHitPosition(GameUnit unit) {
        return unit.getOnHitPosition();
    }

    /** setLifeSteal，按迁出前语义委托 POJO 方法。 */
    public static void setLifeSteal(GameUnit unit, float lifeSteal) {
        unit.setLifeSteal(lifeSteal);
    }

    /** setSpellVamp，按迁出前语义委托 POJO 方法。 */
    public static void setSpellVamp(GameUnit unit, float spellVamp) {
        unit.setSpellVamp(spellVamp);
    }

    /** setUnderControl，按迁出前语义委托 POJO 方法。 */
    public static void setUnderControl(GameUnit unit, boolean underControl) {
        unit.setUnderControl(underControl);
    }

    /** setSummonTotalLife，按迁出前语义委托 POJO 方法。 */
    public static void setSummonTotalLife(GameUnit unit, int totalLifeTimeMs, long nowMillis) {
        unit.setSummonTotalLife(totalLifeTimeMs, nowMillis);
    }

    /** updateShieldState，按迁出前语义委托 POJO 方法。 */
    public static void updateShieldState(GameUnit unit, long currentTimeMillis) {
        unit.updateShieldState(currentTimeMillis);
    }

    /** setTarget，按迁出前语义委托 POJO 方法。 */
    public static void setTarget(GameUnit unit, GameUnit target) {
        unit.setTarget(target);
    }

    /** addListener，按迁出前语义委托 POJO 方法。 */
    public static void addListener(GameUnit unit, GameUnitListener listener) {
        unit.addListener(listener);
    }

    /** 读取getSpeed，按迁出前语义委托 POJO 方法。 */
    public static double getSpeed(GameUnit unit) {
        return unit.getSpeed();
    }

    /** 读取isUnderControl，按迁出前语义委托 POJO 方法。 */
    public static boolean isUnderControl(GameUnit unit) {
        return unit.isUnderControl();
    }

    /** 读取isMoving，按迁出前语义委托 POJO 方法。 */
    public static boolean isMoving(GameUnit unit) {
        return unit.isMoving();
    }

    /** 读取getMoveSpeed，按迁出前语义委托 POJO 方法。 */
    public static double getMoveSpeed(GameUnit unit) {
        return unit.getMoveSpeed();
    }

    /** 读取getMoveMode，按迁出前语义委托 POJO 方法。 */
    public static GameUnit.MoveMode getMoveMode(GameUnit unit) {
        return unit.getMoveMode();
    }

    /** 读取isForceMoveImpact，按迁出前语义委托 POJO 方法。 */
    public static boolean isForceMoveImpact(GameUnit unit) {
        return unit.isForceMoveImpact();
    }

    /** 读取getForceMoveEffectId，按迁出前语义委托 POJO 方法。 */
    public static int getForceMoveEffectId(GameUnit unit) {
        return unit.getForceMoveEffectId();
    }

    /** 读取getMoveHolder，按迁出前语义委托 POJO 方法。 */
    public static GameUnit.MoveHolder getMoveHolder(GameUnit unit) {
        return unit.getMoveHolder();
    }

    /** 读取isForceMoveAppliedControl，按迁出前语义委托 POJO 方法。 */
    public static boolean isForceMoveAppliedControl(GameUnit unit) {
        return unit.isForceMoveAppliedControl();
    }

    /** 读取getNavMap，按迁出前语义委托 POJO 方法。 */
    public static GridNavMap getNavMap(GameUnit unit) {
        return unit.getNavMap();
    }

    /** 读取getCollisionRadius，按迁出前语义委托 POJO 方法。 */
    public static double getCollisionRadius(GameUnit unit) {
        return unit.getCollisionRadius();
    }

    /** 读取getSummonRestLifeTimeMs，按迁出前语义委托 POJO 方法。 */
    public static int getSummonRestLifeTimeMs(GameUnit unit, long nowMillis) {
        return unit.getSummonRestLifeTimeMs(nowMillis);
    }

    /** 读取isInSkillSyncState，按迁出前语义委托 POJO 方法。 */
    public static boolean isInSkillSyncState(GameUnit unit) {
        return unit.isInSkillSyncState();
    }

    /** 读取getAttribute，按迁出前语义委托 POJO 方法。 */
    public static double getAttribute(GameUnit unit, AttributeType type) {
        return unit.getAttribute(type);
    }

    /** 读取getLifeStealPermilleInt，按迁出前语义委托 POJO 方法。 */
    public static int getLifeStealPermilleInt(GameUnit unit) {
        return unit.getLifeStealPermilleInt();
    }

    /** 读取getSpellVampPermilleInt，按迁出前语义委托 POJO 方法。 */
    public static int getSpellVampPermilleInt(GameUnit unit) {
        return unit.getSpellVampPermilleInt();
    }

    /** 读取isInvisibleForSight，按迁出前语义委托 POJO 方法。 */
    public static boolean isInvisibleForSight(GameUnit unit) {
        return unit.isInvisibleForSight();
    }

    /** 读取getDirectionAngle，按迁出前语义委托 POJO 方法。 */
    public static float getDirectionAngle(GameUnit unit) {
        return unit.getDirectionAngle();
    }

    /** 读取getX，按迁出前语义委托 POJO 方法。 */
    public static float getX(GameUnit unit) {
        return unit.getX();
    }

    /** 读取getY，按迁出前语义委托 POJO 方法。 */
    public static float getY(GameUnit unit) {
        return unit.getY();
    }

    /** 读取getZ，按迁出前语义委托 POJO 方法。 */
    public static float getZ(GameUnit unit) {
        return unit.getZ();
    }

    /** 读取getMovementAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleMovementAccess getMovementAccess(GameUnit unit) {
        return unit.getMovementAccess();
    }

    /** 读取getBehaviorAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleUnitBehaviorAccess getBehaviorAccess(GameUnit unit) {
        return unit.getBehaviorAccess();
    }

    /** 读取getCombatAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleCombatAccess getCombatAccess(GameUnit unit) {
        return unit.getCombatAccess();
    }

    /** 读取getSession，按迁出前语义委托 POJO 方法。 */
    public static BattleContextView getSession(GameUnit unit) {
        return unit.getSession();
    }

    /** 读取isHero，按迁出前语义委托 POJO 方法。 */
    public static boolean isHero(GameUnit unit) {
        return unit.isHero();
    }

    /** 读取isNPC，按迁出前语义委托 POJO 方法。 */
    public static boolean isNPC(GameUnit unit) {
        return unit.isNPC();
    }

    /** 读取isSoldier，按迁出前语义委托 POJO 方法。 */
    public static boolean isSoldier(GameUnit unit) {
        return unit.isSoldier();
    }

    /** 读取isCasting，按迁出前语义委托 POJO 方法。 */
    public static boolean isCasting(GameUnit unit) {
        return unit.isCasting();
    }

    /** 读取getMovement，按迁出前语义委托 POJO 方法。 */
    public static UnitMovementState getMovement(GameUnit unit) {
        return unit.getMovement();
    }

    /** 读取getShieldValueRaw，按迁出前语义委托 POJO 方法。 */
    public static int getShieldValueRaw(GameUnit unit) {
        return unit.getShieldValueRaw();
    }

    /** 读取hasBuffType，按迁出前语义委托 POJO 方法。 */
    public static boolean hasBuffType(GameUnit unit, EffectConfig.BuffType buffType) {
        return unit.hasBuffType(buffType);
    }

    /** 读取canAttemptPathFind，按迁出前语义委托 POJO 方法。 */
    public static boolean canAttemptPathFind(GameUnit unit, long nowMillis) {
        return unit.canAttemptPathFind(nowMillis);
    }

    /** 读取canRevealInvisibleForSight，按迁出前语义委托 POJO 方法。 */
    public static boolean canRevealInvisibleForSight(GameUnit unit) {
        return unit.canRevealInvisibleForSight();
    }

    /** setCollisionRadius，按迁出前语义委托 POJO 方法。 */
    public static void setCollisionRadius(GameUnit unit, double collisionRadius) {
        unit.setCollisionRadius(collisionRadius);
    }

    /** setImpactType，按迁出前语义委托 POJO 方法。 */
    public static void setImpactType(GameUnit unit, GameUnit.ImpactType impactType) {
        unit.setImpactType(impactType);
    }

    /** setImpactGroupId，按迁出前语义委托 POJO 方法。 */
    public static void setImpactGroupId(GameUnit unit, GameUnit.ImpactGroup impactGroup) {
        unit.setImpactGroupId(impactGroup);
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
}
