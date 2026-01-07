package com.gzc.just.play.last.war.sceneserver.buff;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 属性修改记录
 * 用于记录和恢复单位属性的修改
 */
public class AttributeModificationRecord {
    private static final Logger log = LoggerFactory.getLogger(AttributeModificationRecord.class);
    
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
            log.warn("尝试恢复属性时，目标单位为null");
            return;
        }
        
        // 恢复物理攻击力
        if (physicalAttackModification != 0) {
            unit.setPhysicalAttack(unit.getPhysicalAttack() - physicalAttackModification);
            log.debug("恢复单位 {} 的物理攻击力: -{}", unit.getObjectId(), physicalAttackModification);
        }
        
        // 恢复物理防御力
        if (physicalDefenseModification != 0) {
            unit.setPhysicalDefense(unit.getPhysicalDefense() - physicalDefenseModification);
            log.debug("恢复单位 {} 的物理防御力: -{}", unit.getObjectId(), physicalDefenseModification);
        }
        
        // 恢复移动速度
        if (moveSpeedModification != 0.0) {
            unit.setMoveSpeed(unit.getMoveSpeed() - moveSpeedModification);
            log.debug("恢复单位 {} 的移动速度: -{}", unit.getObjectId(), moveSpeedModification);
        }
        
        // 恢复攻击速度
        if (attackSpeedModification != 0) {
            unit.setAttackSpeed(unit.getAttackSpeed() - attackSpeedModification);
            log.debug("恢复单位 {} 的攻击速度: -{}", unit.getObjectId(), attackSpeedModification);
        }
        
        // 恢复暴击率
        if (critRateModification != 0) {
            unit.setCritRate(unit.getCritRate() - critRateModification);
            log.debug("恢复单位 {} 的暴击率: -{}", unit.getObjectId(), critRateModification);
        }
    }
    
    /**
     * 记录物理攻击力修改
     */
    public void recordPhysicalAttack(int modification) {
        this.physicalAttackModification += modification;
        log.debug("记录物理攻击力修改: +{}, 总计: {}", modification, physicalAttackModification);
    }
    
    /**
     * 记录物理防御力修改
     */
    public void recordPhysicalDefense(int modification) {
        this.physicalDefenseModification += modification;
        log.debug("记录物理防御力修改: +{}, 总计: {}", modification, physicalDefenseModification);
    }
    
    /**
     * 记录移动速度修改
     */
    public void recordMoveSpeed(double modification) {
        this.moveSpeedModification += modification;
        log.debug("记录移动速度修改: +{}, 总计: {}", modification, moveSpeedModification);
    }
    
    /**
     * 记录攻击速度修改
     */
    public void recordAttackSpeed(int modification) {
        this.attackSpeedModification += modification;
        log.debug("记录攻击速度修改: +{}, 总计: {}", modification, attackSpeedModification);
    }
    
    /**
     * 记录暴击率修改
     */
    public void recordCritRate(int modification) {
        this.critRateModification += modification;
        log.debug("记录暴击率修改: +{}, 总计: {}", modification, critRateModification);
    }
    
    // Getters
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