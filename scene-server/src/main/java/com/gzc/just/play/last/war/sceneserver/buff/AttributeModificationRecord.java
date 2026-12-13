package com.gzc.just.play.last.war.sceneserver.buff;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 属性修改记录
 * 用于记录和恢复单位属性的修改
 */
public class AttributeModificationRecord implements InBattleService {

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameUnitTableDao gameUnitTableDao = new GameUnitTableDao();
    private static final Logger LOGGER = LoggerFactory.getLogger(AttributeModificationRecord.class);

    // 记录的属性修改值
    private int physicalAttackModification = 0;

    private int physicalDefenseModification = 0;

    private double moveSpeedModification = 0.0;

    private int attackSpeedModification = 0;

    private int critRateModification = 0;

    // 记录目标单位
    private GameUnit targetUnit;

    /**
     * 默认构造函数
     */
    public AttributeModificationRecord() {
        // 空构造函数
    }

    /**
     * 构造函数
     */
    public AttributeModificationRecord(GameUnit targetUnit) {
        this.targetUnit = targetUnit;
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
            gameUnitTableDao.updatePhysicalAttack(unit, unit.getPhysicalAttack() - physicalAttackModification);
            LOGGER.debug("Restored physical attack of unit {}: -{}", unit.getObjectId(), physicalAttackModification);
        }

        // 恢复物理防御力
        if (physicalDefenseModification != 0) {
            gameUnitTableDao.updatePhysicalDefense(unit, unit.getPhysicalDefense() - physicalDefenseModification);
            LOGGER.debug("Restored physical defense of unit {}: -{}", unit.getObjectId(), physicalDefenseModification);
        }

        // 恢复移动速度
        if (moveSpeedModification != 0.0) {
            gameUnitWriteDao.setMoveSpeed(unit, gameUnitQueryService.getMoveSpeed(unit) - moveSpeedModification);
            LOGGER.debug("Restored move speed of unit {}: -{}", unit.getObjectId(), moveSpeedModification);
        }

        // 恢复攻击速度
        if (attackSpeedModification != 0) {
            gameUnitQueryService.getCombatAccess(unit).addAttackSpeed(unit, -attackSpeedModification);
            LOGGER.debug("Restored attack speed of unit {}: -{}", unit.getObjectId(), attackSpeedModification);
        }

        // 恢复暴击率
        if (critRateModification != 0) {
            gameUnitWriteDao.setCritRate(unit, unit.getCritRate() - critRateModification);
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
