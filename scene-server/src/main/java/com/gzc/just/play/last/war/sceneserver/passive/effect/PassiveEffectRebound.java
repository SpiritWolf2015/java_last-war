package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 反弹（对齐 C++ `SSPassitiveEffect_Rebound`）。
 */
public class PassiveEffectRebound implements PassiveEffect {

    private final PassiveEffectConfig cfg;

    public PassiveEffectRebound(PassiveEffectConfig cfg) {
        this.cfg = cfg;
    }

    @Override
    public PassiveEffectType getType() {
        return PassiveEffectType.REBOUND;
    }

    @Override
    public void trigger(GameUnit owner, GameUnit target, int para1, int para2, int para3, long nowMillis) {
        if (owner == null) {
            return;
        }
        if (target == null || target.isDead()) {
            return;
        }

        int value = 0;
        // base + percent*para1/1000
        value += cfg.getBase();
        value += Math.round(cfg.getPercentPermille() * (para1 / 1000.0f));

        // + targetHealthPercent*targetMaxHP/1000
        value += Math.round(cfg.getTargetMaxHpPercentPermille() * (target.getMaxHealth() / 1000.0f));

        // + targetHealthPercent*selfMaxHP/1000 （按文档：混入 self 的 MaxHP 项）
        value += Math.round(cfg.getSelfMaxHpPercentPermille() * (owner.getMaxHealth() / 1000.0f));

        if (value <= 0) {
            return;
        }

        // 对齐 C++ ChangeCurHP(-value) 的最小近似：按最终伤害直接扣血（包含护盾吸收）。
        // 反弹属于“非普攻伤害”语义，统一走 SkillHurt/Hurted 的被动触发链。
        target.takeFinalDamageWithPassive(value, owner, false, value, nowMillis);

    }

    @Override
    public boolean isFinished() {
        return true;
    }
}
