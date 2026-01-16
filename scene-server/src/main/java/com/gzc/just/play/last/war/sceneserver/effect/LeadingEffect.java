package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

import java.util.List;

/**
 * 引导效果（对齐 C++ `CSSSkillEffect_Leading` 的最小闭环）。
 * <p>
 * 当前实现：
 * - Begin：记录引导结束时间（startTime + duration）
 * - Update：若施法者被控/死亡则中断（forceStop），不触发 endNextEffectIds；到期则成功结束并触发 endNextEffectIds
 */
public class LeadingEffect extends SkillEffect {

    private long endAtMillis;

    public LeadingEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
        this.endAtMillis = startTime;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        if (!active) {
            long durationMs = config != null ? Math.max(0L, (long) config.getDuration()) : 0L;
            this.endAtMillis = newStartTime + durationMs;
        }
    }

    @Override
    protected void onBegin() {
        long durationMs = config != null ? Math.max(0L, (long) config.getDuration()) : 0L;
        this.endAtMillis = startTime + durationMs;
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (caster == null) {
            return true;
        }

        // 施法者死亡：中断
        if (caster.isDead()) {
            forceStop();
            return true;
        }

        // 被控/沉默等导致引导中断（最小语义）
        if (caster.isStunned() || caster.isSilenced() || caster.isSilent()) {
            forceStop();
            return true;
        }

        // duration<=0：视为立即成功
        if (config == null) {
            return true;
        }

        long durationMs = Math.max(0L, (long) config.getDuration());
        if (durationMs <= 0) {
            return true;
        }

        return currentTime >= endAtMillis;
    }

    @Override
    protected void onEnd() {
        // endNextEffectIds 由 SkillEffect.end() 统一触发（forceStop 时自动跳过）
    }
}
