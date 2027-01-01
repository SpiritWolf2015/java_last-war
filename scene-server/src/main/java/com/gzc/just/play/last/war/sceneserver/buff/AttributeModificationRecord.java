package com.gzc.just.play.last.war.sceneserver.buff;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 属性修改记录
 * 用于记录和恢复单位属性的修改
 */
public class AttributeModificationRecord {

    /** 单位运行态具名写入窄接口，由构造期传入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** 单位运行态具名更新窄接口，由构造期传入。 */
    private final GameUnitTableAccess gameUnitTableAccess;

    /** 单位运行态查询窄接口，由构造期传入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

                private static final Logger LOGGER = LoggerFactory.getLogger(AttributeModificationRecord.class);

    // 记录的属性修改值
    private int physicalAttackModification = 0;

    private int physicalDefenseModification = 0;

    private double moveSpeedModification = 0.0;

    private int attackSpeedModification = 0;

    private int critRateModification = 0;

    // 记录目标单位
    private GameUnit targetUnit;

    /** 本场单位能力域访问回退服务，由 BuffInstance 下传。 */
    private final BattleUnitAccessFallbackService accessFallback;

    /** 构造函数 */
    public AttributeModificationRecord(BattleUnitAccessFallbackService accessFallback,
        GameUnitQueryAccess gameUnitQueryAccess, GameUnitTableAccess gameUnitTableAccess,
            GameUnitWriteAccess gameUnitWriteAccess) {
        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.gameUnitTableAccess = gameUnitTableAccess;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.accessFallback = accessFallback;
    }

    /** 解析本场战斗能力域，未下传回退服务时落到单位所属战斗。 */
    private BattleCombatAccess combatAccess(GameUnit unit) {
        return accessFallback != null ? accessFallback.getCombatAccess(unit) : unit.getBattleSession();
    }

    /**
     * 恢复所有属性修改
     */
    public void restore(GameUnit unit) {
        if (unit == null) {
            LOGGER.warn("Failed to restore attributes: target unit is null");
            return;
        }

        // 恢复物理攻击力
        if (physicalAttackModification != 0) {
            gameUnitTableAccess.updatePhysicalAttack(unit, unit.getPhysicalAttack() - physicalAttackModification);
            LOGGER.debug("Restored physical attack of unit {}: -{}", unit.getObjectId(), physicalAttackModification);
        }

        // 恢复物理防御力
        if (physicalDefenseModification != 0) {
            gameUnitTableAccess.updatePhysicalDefense(unit, unit.getPhysicalDefense() - physicalDefenseModification);
            LOGGER.debug("Restored physical defense of unit {}: -{}", unit.getObjectId(), physicalDefenseModification);
        }

        // 恢复移动速度
        if (moveSpeedModification != 0.0) {
            gameUnitWriteAccess.setMoveSpeed(unit, gameUnitQueryAccess.getMoveSpeed(unit) - moveSpeedModification);
            LOGGER.debug("Restored move speed of unit {}: -{}", unit.getObjectId(), moveSpeedModification);
        }

        // 恢复攻击速度
        if (attackSpeedModification != 0) {
            combatAccess(unit).addAttackSpeed(unit, -attackSpeedModification);
            LOGGER.debug("Restored attack speed of unit {}: -{}", unit.getObjectId(), attackSpeedModification);
        }

        // 恢复暴击率
        if (critRateModification != 0) {
            gameUnitWriteAccess.setCritRate(unit, unit.getCritRate() - critRateModification);
            LOGGER.debug("Restored crit rate of unit {}: -{}", unit.getObjectId(), critRateModification);
        }
    }

    /**
     * 记录物理攻击力修改
     */
    public void recordPhysicalAttack(int modification) {
        this.physicalAttackModification += modification;
        LOGGER.debug("Recorded physical attack modification: +{}, total: {}", modification, physicalAttackModification);
    }

    /**
     * 记录物理防御力修改
     */
    public void recordPhysicalDefense(int modification) {
        this.physicalDefenseModification += modification;
        LOGGER.debug("Recorded physical defense modification: +{}, total: {}", modification,
            physicalDefenseModification);
    }

    /**
     * 记录移动速度修改
     */
    public void recordMoveSpeed(double modification) {
        this.moveSpeedModification += modification;
        LOGGER.debug("Recorded move speed modification: +{}, total: {}", modification, moveSpeedModification);
    }

    /**
     * 记录攻击速度修改
     */
    public void recordAttackSpeed(int modification) {
        this.attackSpeedModification += modification;
        LOGGER.debug("Recorded attack speed modification: +{}, total: {}", modification, attackSpeedModification);
    }

    /**
     * 记录暴击率修改
     */
    public void recordCritRate(int modification) {
        this.critRateModification += modification;
        LOGGER.debug("Recorded crit rate modification: +{}, total: {}", modification, critRateModification);
    }

    // Getter 方法
    public int getPhysicalAttackModification() {
        return physicalAttackModification;
    }

    public int getPhysicalDefenseModification() {
        return physicalDefenseModification;
    }

    public double getMoveSpeedModification() {
        return moveSpeedModification;
    }

    public int getAttackSpeedModification() {
        return attackSpeedModification;
    }

    public int getCritRateModification() {
        return critRateModification;
    }

    public GameUnit getTargetUnit() {
        return targetUnit;
    }

    public void setTargetUnit(GameUnit targetUnit) {
        this.targetUnit = targetUnit;
    }
}
