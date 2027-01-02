package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffect;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectBloodSeek;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectRebound;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectRelive;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;

/**
 * 被动效果对象工厂。
 */
public final class PassiveEffectService implements InBattleService {

    /** 由编译期图构造。 */
    @Inject
    public PassiveEffectService() {
    }
    public PassiveEffect create(PassiveEffectConfig cfg, GameUnit owner,
        UnitCapabilityProviderAccess capabilityProvider, BattleUnitAccessFallbackService accessFallback) {
        if (cfg == null || cfg.getType() == null) {
            return null;
        }
        var switchKey = cfg.getType();
        if (switchKey == PassiveEffectType.BLOOD_SEEK) {
            return new PassiveEffectBloodSeek(cfg, accessFallback);
        } else if (switchKey == PassiveEffectType.REBOUND) {
            return new PassiveEffectRebound(cfg, accessFallback);
        } else if (switchKey == PassiveEffectType.RELIVE) {
            return new PassiveEffectRelive(cfg, owner, capabilityProvider, accessFallback);
        }
        throw new IllegalArgumentException("Unsupported switch value: " + switchKey);
    }
}
