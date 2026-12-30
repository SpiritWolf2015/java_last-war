package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleModelConsts;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryDao;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.UnitConsts;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.process.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

/**
 * 单位状态查询与能力域获取（由 GameUnitUtils 按职责拆分，规则 4.1 四层架构）。
 */
@BattleScope
public class GameUnitQueryService implements InBattleService {

    /** 本场单位能力域访问回退服务，由装配期绑定；未绑定时回落到单位所属战斗。 */
    private BattleUnitAccessFallbackService accessFallback;

    @Inject
    public GameUnitQueryService() {
    }

    /** 装配期绑定本场单位能力域访问回退服务。 */
    public void bindAccessFallback(BattleUnitAccessFallbackService accessFallback) {
        this.accessFallback = accessFallback;
    }

    private static UnitMovementState movementOf(GameUnit unit) {
        UnitMovementState movement = unit.getMovement();
        return movement != null ? movement : BattleValueFactoryDao.unitMovementState();
    }

/** 归一化偏移向量：null 兜底为零向量并复制值，供位置派生使用。 */
    public static Vector3 sanitizeOffset(Vector3 offset) {
        if (offset == null) {
            return Vector3.ZERO;
        }
        return BattleValueFactoryDao.vector3(offset.getX(), offset.getY(), offset.getZ());
    }
/** 将偏移叠加到基准坐标：基准为 null 时返回 null。 */
    public static Position applyPositionOffset(Position basePos, Vector3 offset) {
        if (basePos == null) {
            return null;
        }
        Vector3 safeOffset = sanitizeOffset(offset);
        return BattleValueFactoryDao.position(
            basePos.getX() + safeOffset.getX(),
            basePos.getY() + safeOffset.getY(),
            basePos.getZ() + safeOffset.getZ());
    }
/** getEmitPosition，按迁出前语义委托 POJO 方法。 */
    public static Position getEmitPosition(GameUnit unit) {
        return applyPositionOffset(GameObjectService.getPosition(unit), unit.getEmitPosOffsetOverride());
    }
/** getOnHitPosition，按迁出前语义委托 POJO 方法。 */
    public static Position getOnHitPosition(GameUnit unit) {
        return applyPositionOffset(GameObjectService.getPosition(unit), unit.getOnHitPosOffsetOverride());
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
        return state != null && SkillStateService.isRunning(state);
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
        return BattleMathService.truncToInt(unit.getLifeSteal());
    }
/** 读取getSpellVampPermilleInt，按迁出前语义委托 POJO 方法。 */
    public static int getSpellVampPermilleInt(GameUnit unit) {
        return BattleMathService.truncToInt(unit.getSpellVamp());
    }
/** 读取isInvisibleForSight，按迁出前语义委托 POJO 方法。 */
    public static boolean isInvisibleForSight(GameUnit unit) {
        return unit.getSightInvisibleCounter() > 0 || hasBuffType(unit, BuffType.STEALTH);
    }
/** 读取getDirectionAngle，按迁出前语义委托 POJO 方法。 */
    public static float getDirectionAngle(GameUnit unit) {
        Vector3 dir = GameObjectService.getDirection(unit);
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
        return session != null ? session : new BattleUnitBehaviorService(new NpcAiKindService(new NpcService()));
    }
/** 读取getCombatAccess，按迁出前语义委托 POJO 方法。 */
    public static BattleCombatAccess getCombatAccess(GameUnit unit) {
        BattleCombatAccess session = unit == null ? null : unit.getBattleSession();
        return session != null ? session : new BattleUnitCombatService(new UnitCapabilityProvider());
    }
/** 单位只读查询能力：按 objguid 取单位与单位组件。 */
    public BattleUnitLookup getUnitLookup(GameUnit unit) {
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
    public BattleConfigLookup getConfigLookup(GameUnit unit) {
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
        return state != null && SkillStateService.isRunning(state);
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
