package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 吸血追踪（对齐 C++ `SSPassitiveEffect_BloodSeek`）。
 */
public class PassiveEffectBloodSeek implements InBattleService, PassiveEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final PassiveEffectConfig cfg;

    public PassiveEffectBloodSeek(PassiveEffectConfig cfg) {
        this.cfg = cfg;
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

        gameUnitQueryService.getCombatAccess(owner).heal(owner, value);
    }

    @Override
    public boolean isFinished() {
        // 瞬时效果
        return true;
    }
}
