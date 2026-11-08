package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗结果
 *
 * 包含伤害结果和附加效果（如生命偷取、击杀等）
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class CombatResult implements InBattlePojo {

    private final DamageResult damageResult;    // 伤害结果

    private final int lifeSteal;                // 生命偷取量

    private final boolean targetKilled;         // 是否击杀目标

    public CombatResult(DamageResult damageResult, int lifeSteal, boolean targetKilled) {
        this.damageResult = damageResult;
        this.lifeSteal = lifeSteal;
        this.targetKilled = targetKilled;
    }

    public DamageResult getDamageResult() {
        return damageResult;
    }

    public int getLifeSteal() {
        return lifeSteal;
    }

    public boolean isTargetKilled() {
        return targetKilled;
    }

    @Override
    public String toString() {
        return String.format("CombatResult{damage=%d, lifeSteal=%d, killed=%b, critical=%b, dodged=%b}",
            damageResult.getFinalDamage(), lifeSteal, targetKilled,
            damageResult.isCritical(), damageResult.isDodged());
    }
}
