package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 反弹（对齐 C++ `SSPassitiveEffect_Rebound`）。
 */
public class PassiveEffectRebound implements InBattleService, PassiveEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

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
        // base + percent*para1/1000（对齐 C++：float->int 截断）
        value += cfg.getBase();
        value += (int) (cfg.getPercentPermille() * (para1 / 1000.0f));

        // + targetHealthPercent*targetMaxHP/1000（对齐 C++：float->int 截断）
        value += (int) (cfg.getTargetMaxHpPercentPermille() * (target.getMaxHealth() / 1000.0f));

        // + targetHealthPercent*selfMaxHP/1000
        // 注意：对齐 C++ `SSPassitiveEffect_Rebound`，这里也使用 targetHealthPercent（不是 selfHealthPercent）。
        value += (int) (cfg.getTargetMaxHpPercentPermille() * (owner.getMaxHealth() / 1000.0f));

        if (value <= 0) {
            return;
        }

        // 对齐 C++ ChangeCurHP(-value)：直接扣最终血量（不再额外触发 Hurted/SkillHurt 被动链，避免反伤链路递归）。
        gameUnitQueryService.getCombatAccess(target).takeFinalDamage(target, value, owner);

    }

    @Override
    public boolean isFinished() {
        return true;
    }
}
