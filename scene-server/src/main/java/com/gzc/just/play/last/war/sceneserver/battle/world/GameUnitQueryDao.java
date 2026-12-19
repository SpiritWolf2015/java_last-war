package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleModelConsts;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveMode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.UnitConsts;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * 单位状态查询的 dao 层承载者（由 GameUnitQueryService 按职责下沉，规则 4.1 四层架构）。
 *
 * <p>只承接纯值 / POJO 委托方法，SHALL NOT 持有 service 层实现类型，
 * SHALL NOT 在运行期手工 new 三层契约类；值换算与能力域兜底分别由
 * BattleUnitAccessFallbackService 承担。
 */
@BattleScope
public class GameUnitQueryDao implements InBattleDao {
    @Inject
    public GameUnitQueryDao() {
    }

    /** 取得本场效果链能力，供 capabilityOf 等就近入口复用。 */
    private BattleEffectChainAccess getEffectChain(GameUnit unit) {
        return unit == null ? null : unit.getBattleSession();
    }

    private UnitMovementState movementOf(GameUnit unit) {
        UnitMovementState movement = unit.getMovement();
        return movement != null ? movement : new UnitMovementState();
    }

    public Vector3 sanitizeOffset(Vector3 offset) {
        if (offset == null) {
            return Vector3.ZERO;
        }
        return new Vector3(offset.getX(), offset.getY(), offset.getZ());
    }

    public Position applyPositionOffset(Position basePos, Vector3 offset) {
        if (basePos == null) {
            return null;
        }
        Vector3 safeOffset = sanitizeOffset(offset);
        return new Position(
            basePos.getX() + safeOffset.getX(),
            basePos.getY() + safeOffset.getY(),
            basePos.getZ() + safeOffset.getZ());
    }

    public double getSpeed(GameUnit unit) {
        return movementOf(unit).speed;
    }

    public boolean isUnderControl(GameUnit unit) {
        return movementOf(unit).underControl;
    }

    public boolean isMoving(GameUnit unit) {
        return movementOf(unit).moving;
    }

    public double getMoveSpeed(GameUnit unit) {
        return movementOf(unit).moveSpeed;
    }

    public MoveMode getMoveMode(GameUnit unit) {
        return movementOf(unit).moveMode;
    }

    public boolean isForceMoveImpact(GameUnit unit) {
        return movementOf(unit).forceMoveImpact;
    }

    public int getForceMoveEffectId(GameUnit unit) {
        return movementOf(unit).forceMoveEffectId;
    }

    public boolean isForceMoveAppliedControl(GameUnit unit) {
        return movementOf(unit).forceMoveAppliedControl;
    }

    public GridNavMap getNavMap(GameUnit unit) {
        return movementOf(unit).navMap;
    }

    public double getCollisionRadius(GameUnit unit) {
        double v = unit.getCollisionRadiusOverride();
        return Double.isNaN(v) ? UnitConsts.DEFAULT_UNIT_RADIUS : v;
    }

    public int getSummonRestLifeTimeMs(GameUnit unit, long nowMillis) {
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

    public double getAttribute(GameUnit unit, AttributeType type) {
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
    public float getX(GameUnit unit) {
        return (float) unit.getPosX();
    }

    public float getY(GameUnit unit) {
        return (float) unit.getPosY();
    }

    public float getZ(GameUnit unit) {
        return (float) unit.getPosZ();
    }

    public boolean isHero(GameUnit unit) {
        return unit.getObjectType() == GameObjectType.HERO;
    }

    public boolean isNPC(GameUnit unit) {
        GameObjectType type = unit.getObjectType();
        return type == GameObjectType.NPC || type == GameObjectType.MONSTER
            || type == GameObjectType.BUILDING || type == GameObjectType.SOLDIER;
    }

    public boolean isSoldier(GameUnit unit) {
        return unit.getObjectType() == GameObjectType.SOLDIER;
    }

    public UnitMovementState getMovement(GameUnit unit) {
        return unit.getMovement();
    }

    public int getShieldValueRaw(GameUnit unit) {
        return unit.getShieldValue();
    }

    public boolean canAttemptPathFind(GameUnit unit, long nowMillis) {
        return (nowMillis - movementOf(unit).lastPathFailStartTimeMillis)
            >= BattleModelConsts.PATHFIND_FAIL_THROTTLE_MS;
    }

    public boolean canRevealInvisibleForSight(GameUnit unit) {
        return unit.getSightRevealCounter() > 0;
    }

    public float normalizePermille(float value) {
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
