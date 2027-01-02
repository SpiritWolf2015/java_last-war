package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 单位状态写入（由 GameUnitUtils 按职责拆分，规则 4.1 四层架构）。
 */
@BattleScope
public class GameUnitWriteDao implements InBattleDao, GameUnitWriteAccess {

    /** 技能状态判定服务，由编译期图注入。 */
    private final SkillStateAccess skillStateAccess;
    @Inject
    public GameUnitWriteDao(SkillStateAccess skillStateAccess) {
        this.skillStateAccess = skillStateAccess;
    }

    private UnitMovementState movementOf(GameUnit unit) {
        UnitMovementState movement = unit.getMovement();
        return movement != null ? movement : new UnitMovementState();
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GameUnitWriteDao.class);

        /** 归一化偏移向量，与 GameUnitQueryDao.sanitizeOffset 逐字等价。 */
    private Vector3 sanitizeOffset(Vector3 offset) {
        if (offset == null) {
            return Vector3.ZERO;
        }
        return new Vector3(offset.getX(), offset.getY(), offset.getZ());
    }

    /** 归一化千分比数值，与 GameUnitQueryDao.normalizePermille 逐字等价。 */
    private float normalizePermille(float value) {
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
/** 设置PersonalCp，按迁出前语义做边界约束。 */
    public void setPersonalCp(GameUnit unit, int personalCp) {
        unit.setPersonalCp(Math.max(0, personalCp));
    }
/** 设置TeamCp，按迁出前语义做边界约束。 */
    public void setTeamCp(GameUnit unit, int teamCp) {
        unit.setTeamCp(Math.max(0, teamCp));
    }
/** 设置HealthRecoverDelay，按迁出前语义做边界约束。 */
    public void setHealthRecoverDelay(GameUnit unit, long healthRecoverDelay) {
        unit.setHealthRecoverDelay(Math.max(0, healthRecoverDelay));
    }
/** 设置ManaRecoverDelay，按迁出前语义做边界约束。 */
    public void setManaRecoverDelay(GameUnit unit, long manaRecoverDelay) {
        unit.setManaRecoverDelay(Math.max(0, manaRecoverDelay));
    }
/** 设置AttackDist，按迁出前语义做边界约束。 */
    public void setAttackDist(GameUnit unit, int attackDist) {
        unit.setAttackDist(Math.max(0, attackDist));
    }
/** 设置CurrentAttackerObjGuid，按迁出前语义做边界约束。 */
    public void setCurrentAttackerObjGuid(GameUnit unit, long currentAttackerObjGuid) {
        unit.setCurrentAttackerObjGuid(Math.max(0, currentAttackerObjGuid));
    }
/** 设置CurrentEnemyObjGuid，按迁出前语义做边界约束。 */
    public void setCurrentEnemyObjGuid(GameUnit unit, long currentEnemyObjGuid) {
        unit.setCurrentEnemyObjGuid(Math.max(0, currentEnemyObjGuid));
    }
/** 设置CooldownReducePermille，按迁出前语义做边界约束。 */
    public void setCooldownReducePermille(GameUnit unit, int cooldownReducePermille) {
        unit.setCooldownReducePermille(Math.max(0, Math.min(1000, cooldownReducePermille)));
    }
/** 设置CritDamage，按迁出前语义做边界约束。 */
    public void setCritDamage(GameUnit unit, int critDamage) {
        unit.setCritDamage(Math.max(0, critDamage));
    }
/** 设置ArmorPenetration，按迁出前语义做边界约束。 */
    public void setArmorPenetration(GameUnit unit, int armorPenetration) {
        unit.setArmorPenetration(Math.max(0, armorPenetration));
    }
/** 设置MagicPenetration，按迁出前语义做边界约束。 */
    public void setMagicPenetration(GameUnit unit, int magicPenetration) {
        unit.setMagicPenetration(Math.max(0, magicPenetration));
    }
/** 设置ArmorPenetrationPercentPermille，按迁出前语义做边界约束。 */
    public void setArmorPenetrationPercentPermille(GameUnit unit, int armorPenetrationPercentPermille) {
        unit.setArmorPenetrationPercentPermille(Math.max(0, Math.min(1000, armorPenetrationPercentPermille)));
    }
/** 设置MagicPenetrationPercentPermille，按迁出前语义做边界约束。 */
    public void setMagicPenetrationPercentPermille(GameUnit unit, int magicPenetrationPercentPermille) {
        unit.setMagicPenetrationPercentPermille(Math.max(0, Math.min(1000, magicPenetrationPercentPermille)));
    }
/** 设置DamageReduceRate，按迁出前语义做边界约束。 */
    public void setDamageReduceRate(GameUnit unit, int damageReduceRate) {
        unit.setDamageReduceRate(Math.max(0, Math.min(10000, damageReduceRate)));
    }
/** 设置PhysicalDamageReduceNum，按迁出前语义做边界约束。 */
    public void setPhysicalDamageReduceNum(GameUnit unit, int physicalDamageReduceNum) {
        unit.setPhysicalDamageReduceNum(Math.max(0, physicalDamageReduceNum));
    }
/** 设置PhysicalDamageReduceRate，按迁出前语义做边界约束。 */
    public void setPhysicalDamageReduceRate(GameUnit unit, int physicalDamageReduceRate) {
        unit.setPhysicalDamageReduceRate(Math.max(0, Math.min(10000, physicalDamageReduceRate)));
    }
/** 设置MagicDamageReduceNum，按迁出前语义做边界约束。 */
    public void setMagicDamageReduceNum(GameUnit unit, int magicDamageReduceNum) {
        unit.setMagicDamageReduceNum(Math.max(0, magicDamageReduceNum));
    }
/** 设置MagicDamageReduceRate，按迁出前语义做边界约束。 */
    public void setMagicDamageReduceRate(GameUnit unit, int magicDamageReduceRate) {
        unit.setMagicDamageReduceRate(Math.max(0, Math.min(10000, magicDamageReduceRate)));
    }
/** 设置TrueDamageReduceNum，按迁出前语义做边界约束。 */
    public void setTrueDamageReduceNum(GameUnit unit, int trueDamageReduceNum) {
        unit.setTrueDamageReduceNum(Math.max(0, trueDamageReduceNum));
    }
/** 设置TrueDamageReduceRate，按迁出前语义做边界约束。 */
    public void setTrueDamageReduceRate(GameUnit unit, int trueDamageReduceRate) {
        unit.setTrueDamageReduceRate(Math.max(0, Math.min(10000, trueDamageReduceRate)));
    }
/** 设置SightInvisibleCounter，按迁出前语义做边界约束。 */
    public void setSightInvisibleCounter(GameUnit unit, int sightInvisibleCounter) {
        unit.setSightInvisibleCounter(Math.max(0, sightInvisibleCounter));
    }
/** 设置SightRevealCounter，按迁出前语义做边界约束。 */
    public void setSightRevealCounter(GameUnit unit, int sightRevealCounter) {
        unit.setSightRevealCounter(Math.max(0, sightRevealCounter));
    }
/** 设置Speed，按迁出前语义写入。 */
    public void setSpeed(GameUnit unit, double speed) {
        movementOf(unit).speed = speed;
    }
/** 设置Moving，按迁出前语义写入。 */
    public void setMoving(GameUnit unit, boolean moving) {
        movementOf(unit).moving = moving;
    }
/** 设置MoveSpeed，按迁出前语义写入。 */
    public void setMoveSpeed(GameUnit unit, double moveSpeed) {
        movementOf(unit).moveSpeed = moveSpeed;
    }
/** 设置MoveMode，按迁出前语义写入。 */
    public void setMoveMode(GameUnit unit, MoveMode moveMode) {
        movementOf(unit).moveMode = moveMode;
    }
/** 设置HasMoveTarget，按迁出前语义写入。 */
    public void setHasMoveTarget(GameUnit unit, boolean hasMoveTarget) {
        movementOf(unit).hasMoveTarget = hasMoveTarget;
    }
/** 设置ForceMoveEndTimeMillis，按迁出前语义写入。 */
    public void setForceMoveEndTimeMillis(GameUnit unit, long forceMoveEndTimeMillis) {
        movementOf(unit).forceMoveEndTimeMillis = forceMoveEndTimeMillis;
    }
/** 设置ForceMoveSpeed，按迁出前语义写入。 */
    public void setForceMoveSpeed(GameUnit unit, double forceMoveSpeed) {
        movementOf(unit).forceMoveSpeed = forceMoveSpeed;
    }
/** 设置ForceMoveImpact，按迁出前语义写入。 */
    public void setForceMoveImpact(GameUnit unit, boolean forceMoveImpact) {
        movementOf(unit).forceMoveImpact = forceMoveImpact;
    }
/** 设置MovePath，按迁出前语义写入。 */
    public void setMovePath(GameUnit unit, java.util.List<WorldPoint> movePath) {
        movementOf(unit).movePath = movePath;
    }
/** 设置MovePathIndex，按迁出前语义写入。 */
    public void setMovePathIndex(GameUnit unit, int movePathIndex) {
        movementOf(unit).movePathIndex = movePathIndex;
    }
/** 设置ForceMoveEffectId，按迁出前语义写入。 */
    public void setForceMoveEffectId(GameUnit unit, int forceMoveEffectId) {
        movementOf(unit).forceMoveEffectId = forceMoveEffectId;
    }
/** 设置ForceMoveAppliedControl，按迁出前语义写入。 */
    public void setForceMoveAppliedControl(GameUnit unit, boolean forceMoveAppliedControl) {
        movementOf(unit).forceMoveAppliedControl = forceMoveAppliedControl;
    }
/** 设置LastPathFailStartTimeMillis，按迁出前语义写入。 */
    public void setLastPathFailStartTimeMillis(GameUnit unit, long lastPathFailStartTimeMillis) {
        movementOf(unit).lastPathFailStartTimeMillis = lastPathFailStartTimeMillis;
    }
/** 设置NavMap，按迁出前语义写入。 */
    public void setNavMap(GameUnit unit, GridNavMap navMap) {
        movementOf(unit).navMap = navMap;
    }
/** 设置CriticalRate，按迁出前语义写入。 */
    public void setCriticalRate(GameUnit unit, double criticalRate) {
        double v = Math.max(0.0, Math.min(1.0, criticalRate));
        unit.setCriticalRate(v);
        unit.setCritRate((int) Math.round(v * 10000.0));
    }
/** 设置CritRate，按迁出前语义写入。 */
    public void setCritRate(GameUnit unit, int critRate) {
        int v = Math.max(0, Math.min(10000, critRate));
        unit.setCritRate(v);
        unit.setCriticalRate(v / 10000.0);
    }
/** 设置Stunned 状态，按迁出前语义委托 POJO 双参方法。 */
    public void setStunned(GameUnit unit, boolean stunned, long endTime) {
        unit.setStunned(stunned);
        unit.setStunEndTime(endTime);
    }
/** 设置Silenced 状态，按迁出前语义委托 POJO 双参方法。 */
    public void setSilenced(GameUnit unit, boolean silenced, long endTime) {
        unit.setSilenced(silenced);
        unit.setSilenceEndTime(endTime);
    }
/** 设置Rooted 状态，按迁出前语义委托 POJO 双参方法。 */
    public void setRooted(GameUnit unit, boolean rooted, long endTime) {
        unit.setRooted(rooted);
        unit.setRootEndTime(endTime);
    }
/** 设置Blinded 状态，按迁出前语义委托 POJO 双参方法。 */
    public void setBlinded(GameUnit unit, boolean blinded, long endTime) {
        unit.setBlinded(blinded);
        unit.setBlindEndTime(endTime);
    }
/** 设置Disarmed 状态，按迁出前语义委托 POJO 双参方法。 */
    public void setDisarmed(GameUnit unit, boolean disarmed, long endTime) {
        unit.setDisarmed(disarmed);
        unit.setDisarmEndTime(endTime);
    }
/** setEmitPosOffset，按迁出前语义委托 POJO 方法。 */
    public void setEmitPosOffset(GameUnit unit, Vector3 emitPosOffset) {
        unit.setEmitPosOffsetOverride(sanitizeOffset(emitPosOffset));
    }
/** setOnHitPosOffset，按迁出前语义委托 POJO 方法。 */
    public void setOnHitPosOffset(GameUnit unit, Vector3 onHitPosOffset) {
        unit.setOnHitPosOffsetOverride(sanitizeOffset(onHitPosOffset));
    }
/** setLifeSteal，按迁出前语义委托 POJO 方法。 */
    public void setLifeSteal(GameUnit unit, float lifeSteal) {
        unit.setLifeSteal(normalizePermille(lifeSteal));
    }
/** setSpellVamp，按迁出前语义委托 POJO 方法。 */
    public void setSpellVamp(GameUnit unit, float spellVamp) {
        unit.setSpellVamp(normalizePermille(spellVamp));
    }
/** setUnderControl，按迁出前语义委托 POJO 方法。 */
    public void setUnderControl(GameUnit unit, boolean underControl) {
        UnitMovementState movement = movementOf(unit);
        if (!underControl && movement.underControl
            && movement.moveMode == MoveMode.FORCE && movement.forceMoveAppliedControl) {
            BattleMovementAccess movementAccess = unit.getBattleSession();
            if (movementAccess != null) {
                movementAccess.stopMove(unit, false);
            }
        }
        movement.underControl = underControl;
    }
/** setSummonTotalLife，按迁出前语义委托 POJO 方法。 */
    public void setSummonTotalLife(GameUnit unit, int totalLifeTimeMs, long nowMillis) {
        int life = Math.max(0, totalLifeTimeMs);
        unit.setSummonTotalLifeTimeMs(life);
        if (life <= 0) {
            unit.setSummonExpireAtMillis(0);
            return;
        }
        unit.setSummonExpireAtMillis(nowMillis + (long) life);
    }
/** updateShieldState，按迁出前语义委托 POJO 方法。 */
    public void updateShieldState(GameUnit unit, long currentTimeMillis) {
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
    public void setTarget(GameUnit unit, GameUnit target,
        GameUnitTableAccess gameUnitTableAccess) {
        gameUnitTableAccess.updateCurrentTargetObjGuid(unit, target == null ? 0L : target.getObjectId());
        if (target != null) {
            LOGGER.debug("Unit {} set target to {}", unit.getObjectId(), target.getObjectId());
        } else {
            LOGGER.debug("Unit {} cleared target", unit.getObjectId());
        }
    }
/** addListener，按迁出前语义委托 POJO 方法。 */
    public void addListener(GameUnit unit, GameUnitListener listener) {
        if (listener != null && !unit.getListeners().contains(listener)) {
            unit.getListeners().add(listener);
        }
    }
/** 写入通用 NPC AI 句柄。 */
    public void setAiController(GameUnit unit, AiBehaviorAccess controller) {
        BattleEffectChainAccess chain = unit == null ? null : unit.getBattleSession();
        UnitCapabilityProviderAccess provider = chain == null ? null : chain.capabilityProvider();
        if (provider != null) {
            provider.setAiController(unit, controller);
        }
    }
/** setCollisionRadius，按迁出前语义委托 POJO 方法。 */
    public void setCollisionRadius(GameUnit unit, double collisionRadius) {
        unit.setCollisionRadiusOverride(collisionRadius);
    }
/** setImpactType，按迁出前语义委托 POJO 方法。 */
    public void setImpactType(GameUnit unit, ImpactType impactType) {
        unit.setImpactTypeOverride(impactType);
    }
/** setImpactGroupId，按迁出前语义委托 POJO 方法。 */
    public void setImpactGroupId(GameUnit unit, ImpactGroup impactGroup) {
        unit.setImpactGroupOverride(impactGroup);
    }
/** 设置锁定目标 objguid，按迁出前语义做非正数清零。 */
    public void setLockedTargetObjGuid(GameUnit unit, long targetObjGuid) {
        unit.setLockedTargetObjGuid(targetObjGuid > 0 ? targetObjGuid : 0L);
    }
/** 更新技能态快照，按迁出前语义对齐 C++ SyncState 的三参赋值。 */
    public void setSkillSyncState(GameUnit unit, SkillState state, int skillId, long targetGuid) {
        if (state == null || !skillStateAccess.isRunning(state)) {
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
