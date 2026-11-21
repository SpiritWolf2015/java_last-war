package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/** AddEffectCommand：owner 线程内重入本方法。 */
public class AddEffectCommand implements BattleCommand {

    /** 重入参数 effect。 */
    private final SkillEffect effect;

    /** 重入参数 nowMillis。 */
    private final long nowMillis;

    /** 重入参数 triggerDelayOverrideMs。 */
    private final int triggerDelayOverrideMs;

    public AddEffectCommand(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        this.effect = effect;
        this.nowMillis = nowMillis;
        this.triggerDelayOverrideMs = triggerDelayOverrideMs;
    }

    @Override
    public void execute(BattleSession session) {
        session.addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }
}
