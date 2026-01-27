package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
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

    private transient BattleSession session;
    private transient GameUnit leadingTarget;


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

        if (caster != null) {
            this.session = BattleSession.getSessionByUnitId(caster.getObjectId());
        }
        this.leadingTarget = selectTarget();
    }


    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        if (caster == null) {
            return true;
        }

        if (session == null) {
            session = BattleSession.getSessionByUnitId(caster.getObjectId());
        }

        // 施法者死亡：中断
        if (caster.isDead()) {
            forceStop();
            return true;
        }

        // 眩晕/沉默：必断（对齐 C++ Leading）
        if (caster.isStunned() || caster.isSilenced() || caster.isSilent()) {
            forceStop();
            return true;
        }

        if (config == null) {
            return true;
        }

        // 对齐 C++ bIsCheckTargetSta：检查目标状态与锁定目标变化
        if (config.isLeadingCheckTargetState()) {
            if (leadingTarget == null) {
                leadingTarget = selectTarget();
            }
            if (leadingTarget == null || leadingTarget.isDead()) {
                forceStop();
                return true;
            }

            // 英雄引导：锁定目标发生变化则断（对齐 C++ GetLockedTargetGUID 校验）
            if (caster.isHero() && session != null) {
                Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(caster.getObjectId());
                if (playerGuid != null && playerGuid > 0) {
                    Long locked = session.getLockedTarget(playerGuid);
                    if (locked != null && locked > 0 && locked.longValue() != leadingTarget.getObjectId()) {
                        forceStop();
                        return true;
                    }
                }
            }
        }

        // duration<=0：视为立即成功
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

    private GameUnit selectTarget() {
        if (targets == null || targets.isEmpty()) {
            return null;
        }
        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            return t;
        }
        return null;
    }
}

