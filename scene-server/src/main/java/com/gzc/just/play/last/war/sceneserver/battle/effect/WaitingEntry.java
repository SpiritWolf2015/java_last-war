package com.gzc.just.play.last.war.sceneserver.battle.effect;

import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/** WaitingEntry（自 BattleEffectManager 拆分出的顶层类型）。 */
public final class WaitingEntry {
    final SkillEffect effect;

    final long triggerAtMillis;

    WaitingEntry(SkillEffect effect, long triggerAtMillis) {
        this.effect = effect;
        this.triggerAtMillis = triggerAtMillis;
    }
}
