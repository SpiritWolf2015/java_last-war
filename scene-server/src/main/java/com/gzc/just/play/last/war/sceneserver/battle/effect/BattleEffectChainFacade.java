package com.gzc.just.play.last.war.sceneserver.battle.effect;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * 效果链 facade：收敛 battle 线程门禁、递归深度控制与 4 参覆写兼容。
 * <p>
 * BattleSession 仅保留对外 API，内部细节下沉到该 facade + service。
 */
public class BattleEffectChainFacade {

    private static final int EFFECT_CHAIN_MAX_DEPTH = 8;

    private final BattleSession session;
    private final BattleEffectChainService effectChainService;
    private final BooleanSupplier shouldEnqueueToBattleThread;
    private final Predicate<BattleCommand> enqueueWriteIfNeeded;

    /**
     * 兼容：判断子类是否覆写了 4 参 addEffectsFromCfg（主要用于单测的 RecordingSession）。
     */
    private transient Boolean overrideAddEffectsFromCfg4Args;

    public BattleEffectChainFacade(BattleSession session,
                                   BattleEffectChainService effectChainService,
                                   BooleanSupplier shouldEnqueueToBattleThread,
                                   Predicate<BattleCommand> enqueueWriteIfNeeded) {
        this.session = session;
        this.effectChainService = effectChainService;
        this.shouldEnqueueToBattleThread = shouldEnqueueToBattleThread;
        this.enqueueWriteIfNeeded = enqueueWriteIfNeeded;
    }

    public void addEffectsFromCfg(List<Integer> effectIds,
                                  GameUnit caster,
                                  List<GameUnit> targets,
                                  long nowMillis,
                                  GameUnit startSkillUnit,
                                  Skill sourceSkill,
                                  Position chainPos,
                                  Vector3 chainDir) {
        // 兼容测试/扩展：若子类仅覆写了 4 参版本，则优先让其接管（避免触发不到录制逻辑）。
        if (isAddEffectsFromCfg4ArgsOverridden()) {
            session.addEffectsFromCfg(effectIds, caster, targets, nowMillis);
            return;
        }
        addEffectsFromCfgInternal(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, EFFECT_CHAIN_MAX_DEPTH);
    }

    public void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                       GameUnit caster,
                                       List<GameUnit> targets,
                                       long nowMillis,
                                       GameUnit startSkillUnit,
                                       Skill sourceSkill,
                                       Position chainPos,
                                       Vector3 chainDir) {
        addEffectsFromNextCfgsInternal(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, EFFECT_CHAIN_MAX_DEPTH);
    }

    public GameUnit resolveMasterAsHero(GameUnit master) {
        return effectChainService.resolveMasterAsHero(master);
    }

    private boolean isAddEffectsFromCfg4ArgsOverridden() {
        Boolean v = overrideAddEffectsFromCfg4Args;
        if (v != null) {
            return v;
        }
        boolean overridden;
        try {
            java.lang.reflect.Method m = session.getClass().getMethod(
                    "addEffectsFromCfg",
                    java.util.List.class,
                    com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit.class,
                    java.util.List.class,
                    long.class);
            overridden = m.getDeclaringClass() != BattleSession.class;
        } catch (NoSuchMethodException ignore) {
            overridden = false;
        }
        overrideAddEffectsFromCfg4Args = overridden;
        return overridden;
    }

    private void addEffectsFromCfgInternal(List<Integer> effectIds,
                                           GameUnit caster,
                                           List<GameUnit> targets,
                                           long nowMillis,
                                           GameUnit startSkillUnit,
                                           Skill sourceSkill,
                                           Position chainPos,
                                           Vector3 chainDir,
                                           int depth) {
        if (effectIds == null || effectIds.isEmpty() || depth <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread.getAsBoolean()) {
            int nextDepth = depth - 1;
            enqueueWriteIfNeeded.test(s -> addEffectsFromCfgInternal(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, nextDepth));
            return;
        }
        effectChainService.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir);
    }

    private void addEffectsFromNextCfgsInternal(List<EffectConfig.NextEffectCfg> nextCfgs,
                                                GameUnit caster,
                                                List<GameUnit> targets,
                                                long nowMillis,
                                                GameUnit startSkillUnit,
                                                Skill sourceSkill,
                                                Position chainPos,
                                                Vector3 chainDir,
                                                int depth) {
        if (nextCfgs == null || nextCfgs.isEmpty() || depth <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread.getAsBoolean()) {
            int nextDepth = depth - 1;
            enqueueWriteIfNeeded.test(s -> addEffectsFromNextCfgsInternal(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, nextDepth));
            return;
        }
        effectChainService.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir);
    }
}
