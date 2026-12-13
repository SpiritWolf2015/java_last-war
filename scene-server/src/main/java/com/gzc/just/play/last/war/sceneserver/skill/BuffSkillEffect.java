package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** BuffSkillEffect：由 SkillEffectFactory 的匿名 SkillEffect 拆分出的顶层效果类。 */
public class BuffSkillEffect extends SkillEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final SkillEffectFactory owner;

    private final EffectConfig config;

    private final GameUnit caster;

    private final List<GameUnit> targets;

    private final long currentTime;

    public BuffSkillEffect(SkillEffectFactory owner, EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        super(config, caster, targets, currentTime);
        this.owner = owner;
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.currentTime = currentTime;
    }

    @Override
    public void begin() {
        if (active || forceStop) {
            return;
        }
        active = true;
        lastUpdateTimeMillis = startTime;

        // 1) 创建并应用 Buff 实例（每个目标一份）。
        onBegin();

        // 2) 对齐 C++：Begin 时触发 startModelList。
        // 说明：正常情况下 BUFF 是“每个目标一个实例”，因此需要逐目标触发；
        // 但为了兼容“空目标列表”的链式展开测试（以及部分无目标技能），空 targets 也允许触发一次。
        if (config == null || caster == null || targets == null) {
            return;
        }
        BattleEffectChainAccess effectChain = gameUnitQueryService.getEffectChain(caster);
        if (effectChain == null) {
            return;
        }

        if (targets.isEmpty()) {
            if (config.getStartNextEffects() != null && !config.getStartNextEffects().isEmpty()) {
                effectChain.addEffectsFromNextCfgs(config.getStartNextEffects(), caster,
                    targets, startTime, this.startSkillUnit, sourceSkill);
            } else {
                effectChain.addEffectsFromCfg(config.getStartNextEffectIds(), caster,
                    targets, startTime, this.startSkillUnit, sourceSkill);
            }
            return;
        }

        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            if (!owner.isTargetAllowed(config, caster, t)) {
                continue;
            }

            GameUnit startSkillUnitForTarget = (this.startSkillUnit != null) ? this.startSkillUnit : t;
            List<GameUnit> singletonTarget = java.util.Collections.singletonList(t);

            if (config.getStartNextEffects() != null && !config.getStartNextEffects().isEmpty()) {
                effectChain.addEffectsFromNextCfgs(config.getStartNextEffects(), caster,
                    singletonTarget, startTime, startSkillUnitForTarget, sourceSkill);
            } else {
                effectChain.addEffectsFromCfg(config.getStartNextEffectIds(), caster, singletonTarget,
                    startTime, startSkillUnitForTarget, sourceSkill);
            }
        }

    }

    @Override
    public void end() {
        // Buff 生命周期由 BuffManager 接管：这里不触发 endModelList，避免“刚加上就 End”。
        if (!active) {
            return;
        }
        active = false;
        onEnd();
    }

    @Override
    protected void onBegin() {
        for (GameUnit t : targets) {
            if (t == null || t.isDead()) {
                continue;
            }
            if (!owner.isTargetAllowed(config, caster, t)) {
                continue;
            }
            if (gameUnitQueryService.getBuffManager(t) == null) {
                continue;
            }

            GameUnit startSkillUnitForTarget = (this.startSkillUnit != null) ? this.startSkillUnit : t;
            gameUnitQueryService.getBuffManager(t).addBuff(config, caster, startTime, startSkillUnitForTarget,
                sourceSkill);
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        // Buff 生命周期由 BuffManager 接管，这里立即结束即可。
        return true;
    }

    @Override
    protected void onEnd() {
        // no-op
    }
}
