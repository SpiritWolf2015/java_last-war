package com.gzc.just.play.last.war.sceneserver.passive.effect;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 被动效果对象工厂。
 */
public final class PassiveEffectFactory implements InBattleService {

    private PassiveEffectFactory() {
    }

    public static PassiveEffect create(PassiveEffectConfig cfg, GameUnit owner) {
        if (cfg == null || cfg.getType() == null) {
            return null;
        }
        return switch (cfg.getType()) {
            case BLOOD_SEEK -> new PassiveEffectBloodSeek(cfg);
            case REBOUND -> new PassiveEffectRebound(cfg);
            case RELIVE -> new PassiveEffectRelive(cfg, owner);
        };
    }
}
