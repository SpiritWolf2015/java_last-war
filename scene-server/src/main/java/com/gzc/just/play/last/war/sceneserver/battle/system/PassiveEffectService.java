package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffect;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectBloodSeek;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectRebound;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectRelive;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;

/**
 * 被动效果对象工厂。
 */
public class PassiveEffectService implements InBattleService {
    public static PassiveEffect create(PassiveEffectConfig cfg, GameUnit owner,
        UnitCapabilityProvider capabilityProvider) {
        if (cfg == null || cfg.getType() == null) {
            return null;
        }
        var switchKey = cfg.getType();
        if (switchKey == PassiveEffectType.BLOOD_SEEK) {
            return new PassiveEffectBloodSeek(cfg);
        } else if (switchKey == PassiveEffectType.REBOUND) {
            return new PassiveEffectRebound(cfg);
        } else if (switchKey == PassiveEffectType.RELIVE) {
            return new PassiveEffectRelive(cfg, owner, capabilityProvider);
        }
        throw new IllegalArgumentException("Unsupported switch value: " + switchKey);
    }
}
