package com.gzc.just.play.last.war.sceneserver.battle.effect;

import java.util.List;
import java.util.Objects;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * 效果链 facade：收敛 battle 线程门禁与递归深度控制。
 *
 * <p>线程判定与命令投递统一经 {@link BattleThreadContext}，本类 SHALL NOT 持有战斗根对象引用；
 * 子类覆写 4 参 addEffectsFromCfg 的兼容判定由 {@code BattleSession} 在对外入口完成。
 */
@BattleScope
public class BattleEffectChainFacade implements InBattleService {

    private final BattleThreadContext threadContext;

    private final BattleEffectChainService effectChainService;

    @Inject

    public BattleEffectChainFacade(BattleThreadContext threadContext,
        BattleEffectChainService effectChainService) {
        this.threadContext = Objects.requireNonNull(threadContext, "threadContext");
        this.effectChainService = Objects.requireNonNull(effectChainService, "effectChainService");
    }

    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        addEffectsFromCfgInternal(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir, BattleEffectConsts.EFFECT_CHAIN_MAX_DEPTH);
    }

    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        addEffectsFromNextCfgsInternal(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos,
            chainDir, BattleEffectConsts.EFFECT_CHAIN_MAX_DEPTH);
    }

    public GameUnit resolveMasterAsHero(GameUnit master) {
        return effectChainService.resolveMasterAsHero(master);
    }

    void addEffectsFromCfgInternal(List<Integer> effectIds,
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
        if (threadContext.shouldEnqueueToBattleThread()) {
            int nextDepth = depth - 1;
            // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：battle 外线程 → 每战斗 actor 线程
            threadContext.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE,
                new AddEffectsFromCfgCommand(this, effectIds, caster, targets, nowMillis,
                    startSkillUnit, sourceSkill, chainPos, chainDir, nextDepth));
            return;
        }
        effectChainService.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill,
            chainPos, chainDir);
    }

    void addEffectsFromNextCfgsInternal(List<NextEffectCfg> nextCfgs,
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
        if (threadContext.shouldEnqueueToBattleThread()) {
            int nextDepth = depth - 1;
            // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：battle 外线程 → 每战斗 actor 线程
            threadContext.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE,
                new AddEffectsFromNextCfgsCommand(this, nextCfgs, caster, targets,
                    nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, nextDepth));
            return;
        }
        effectChainService.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill,
            chainPos, chainDir);
    }
}
