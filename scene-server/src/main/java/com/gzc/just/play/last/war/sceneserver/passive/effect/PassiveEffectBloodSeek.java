package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 吸血追踪（对齐 C++ `SSPassitiveEffect_BloodSeek`）。
 */
public class PassiveEffectBloodSeek implements PassiveEffect {

        private final PassiveEffectConfig cfg;

    /** 本场单位能力域访问回退服务，由被动效果工厂下传。 */
    private final BattleUnitAccessFallbackService accessFallback;

    public PassiveEffectBloodSeek(PassiveEffectConfig cfg, BattleUnitAccessFallbackService accessFallback) {
        this.cfg = cfg;
        this.accessFallback = accessFallback;
    }

    /** 解析本场战斗能力域，未下传回退服务时落到单位所属战斗。 */
    private BattleCombatAccess combatAccess(GameUnit unit) {
        return accessFallback != null ? accessFallback.getCombatAccess(unit) : unit.getBattleSession();
    }
    @Override
    public PassiveEffectType getType() {
        return PassiveEffectType.BLOOD_SEEK;
    }

    @Override
    public void trigger(GameUnit owner, GameUnit target, int para1, int para2, int para3, long nowMillis) {
        if (owner == null || owner.isDead()) {
            return;
        }

        int value = 0;
        // base + percent*para1/1000（对齐 C++：float->int 截断）
        value += cfg.getBase();
        value += (int) (cfg.getPercentPermille() * (para1 / 1000.0f));

        // + targetHPPercent*targetMaxHP/1000（对齐 C++：float->int 截断）
        if (target != null) {
            value += (int) (cfg.getTargetMaxHpPercentPermille() * (target.getMaxHealth() / 1000.0f));
        }

        // + selfHPPercent*selfMaxHP/1000（对齐 C++：float->int 截断）
        value += (int) (cfg.getSelfMaxHpPercentPermille() * (owner.getMaxHealth() / 1000.0f));

        if (value <= 0) {
            return;
        }

        combatAccess(owner).heal(owner, value);
    }

    @Override
    public boolean isFinished() {
        // 瞬时效果
        return true;
    }
}
