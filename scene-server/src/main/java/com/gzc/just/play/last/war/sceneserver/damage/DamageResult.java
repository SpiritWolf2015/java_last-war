package com.gzc.just.play.last.war.sceneserver.damage;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 伤害结果DTO - 表示一次伤害计算的结果
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DamageResult {
    private long attackerId;            // 攻击者ID
    private long defenderId;            // 防守者ID
    private int baseDamage;             // 基础伤害
    private int damageAfterBonus;       // 加成后伤害
    private int damageAfterDefense;     // 防御后伤害
    private int finalDamage;            // 最终伤害
    
    private DamageType damageType;      // 伤害类型
    private boolean isCritical;         // 是否暴击
    private float criticalMultiplier;   // 暴击倍数
    
    private boolean isLethal;           // 是否致命一击
    private boolean isDodged;           // 是否躲避
    private boolean isResisted;         // 是否抵抗
    
    private long timestamp;             // 时间戳
    private String damageReason;        // 伤害原因（如技能名称）

    /**
     * 构造函数 - 快速创建基础伤害结果
     */
    public DamageResult(long attackerId, long defenderId, int finalDamage, DamageType damageType) {
        this.attackerId = attackerId;
        this.defenderId = defenderId;
        this.finalDamage = finalDamage;
        this.damageType = damageType;
        this.timestamp = System.currentTimeMillis();
        this.baseDamage = finalDamage;
        this.damageAfterBonus = finalDamage;
        this.damageAfterDefense = finalDamage;
        this.isCritical = false;
        this.criticalMultiplier = 1.0f;
        this.isLethal = false;
        this.isDodged = false;
        this.isResisted = false;
    }

    /**
     * 获取伤害描述
     */
    public String getDescription() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%s 对 %s 造成 %d 点%s伤害",
                attackerId, defenderId, finalDamage, damageType.getName()));

        if (isCritical) {
            sb.append(String.format("[暴击x%.1f]", criticalMultiplier));
        }
        if (isDodged) {
            sb.append("[已躲避]");
        }
        if (isResisted) {
            sb.append("[已抵抗]");
        }
        if (isLethal) {
            sb.append("[致命一击]");
        }
        if (damageReason != null && !damageReason.isEmpty()) {
            sb.append(String.format(" - %s", damageReason));
        }

        return sb.toString();
    }

    @Override
    public String toString() {
        return getDescription();
    }
}
