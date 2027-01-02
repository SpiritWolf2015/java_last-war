package com.gzc.just.play.last.war.sceneserver.process;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.effect.StatusEffect;
import com.gzc.just.play.last.war.sceneserver.effect.StatusType;

/**
 * 单位状态效果运行态管理器的无契约全调用面窄接口：由 {@link UnitStatusEffectAccess} 承接，
 * 供跨契约族持有者替代具体类型引用。
 */
public interface UnitStatusEffectAccess {

    void applyEffect(StatusEffect effect);

    void removeEffect(String effectId);

    void removeEffect(StatusEffect effect);

    void removeEffectByType(StatusType statusType);

    void refreshEffect(StatusType statusType);

    void updateEffects(long currentTime, long deltaTime);

    void clearAllEffects();

    StatusEffect getEffect(StatusType statusType);

    boolean hasEffect(StatusType statusType);

    List<StatusEffect> getActiveEffects();

    List<StatusEffect> getEffectsByType(StatusType statusType);

    boolean isControlled();

    boolean isSilenced();

    boolean isFrozen();

    boolean isStunned();

    boolean isInvulnerable();

    double getSpeedModifier();

    double getDamageModifier();

    double getDefenseModifier();

    int getEffectCount();

    String getEffectsSummary();

}
