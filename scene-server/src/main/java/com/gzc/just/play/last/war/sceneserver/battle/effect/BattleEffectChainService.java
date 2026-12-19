package com.gzc.just.play.last.war.sceneserver.battle.effect;

import java.util.Collections;
import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 战斗效果链展开服务。
 * <p>
 * 聚合 BattleSession 中与 AddEffectsFromCfg / AddEffectsFromNextCfgs 相关的实现细节，
 * BattleSession 仅保留 battle 线程边界、对外 facade 与兼容测试覆写的入口。
 */
@BattleScope
public class BattleEffectChainService implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameObjectService gameObjectService;

    private final BattleMathService battleMathService;

    private final BattleConfigLookup configLookup;

    private final BattleEffectChainAccess effectChain;

    private final BattleUnitSpaceLookup unitSpace;

    @Inject

    public BattleEffectChainService(BattleConfigLookup configLookup,
                BattleEffectChainAccess effectChain, BattleUnitSpaceLookup unitSpace,
            GameUnitQueryService gameUnitQueryService, GameObjectService gameObjectService,
            BattleMathService battleMathService) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.gameObjectService = gameObjectService;
        this.battleMathService = battleMathService;
        this.configLookup = configLookup;
        this.effectChain = effectChain;
        this.unitSpace = unitSpace;
    }

    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        if (effectIds == null || effectIds.isEmpty()) {
            return;
        }

        SkillConfigManager cfgMgr = configLookup.getSkillConfig();
        GameUnit master = resolveMasterAsHero(caster);
        if (master == null) {
            master = caster;
        }
        List<GameUnit> resolvedTargets = targets != null ? targets : Collections.emptyList();

        // 对齐 C++ AddEffectsFromCfg：依赖挂接按顺序生效（只认“最近一个被依赖者”）。
        SkillEffect dependedOwner = null;
        List<Integer> dependedArr = null;

        for (Integer idObj : effectIds) {
            int effectId = idObj != null ? idObj : 0;
            if (effectId <= 0) {
                continue;
            }

            EffectConfig cfg = cfgMgr.getEffectConfig(effectId);
            if (cfg == null) {
                continue;
            }

            SkillEffect effect = effectChain.getEffectFactory().createEffect(cfg, master, resolvedTargets, nowMillis);
            if (effect == null) {
                continue;
            }

            applyChainContext(effect, master, startSkillUnit, sourceSkill, chainPos, chainDir);

            if (dependedOwner != null && dependedArr != null && !dependedArr.isEmpty()
                && dependedArr.contains(effectId)) {
                dependedOwner.addDependentEffect(effect);
            }

            List<Integer> selfDependedArr = cfg.getDependentEffectIds();
            if (selfDependedArr != null && !selfDependedArr.isEmpty()) {
                dependedOwner = effect;
                dependedArr = selfDependedArr;
            }

            effectChain.addEffect(effect, nowMillis);
        }
    }

    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        if (nextCfgs == null || nextCfgs.isEmpty()) {
            return;
        }

        SkillConfigManager cfgMgr = configLookup.getSkillConfig();
        GameUnit master = resolveMasterAsHero(caster);
        if (master == null) {
            master = caster;
        }
        List<GameUnit> resolvedTargets = targets != null ? targets : Collections.emptyList();

        // 对齐 C++ AddEffectsFromCfg(nextCfg)：依赖挂接按顺序生效（只认“最近一个被依赖者”）。
        SkillEffect dependedOwner = null;
        NextEffectCfg dependedOwnerCfg = null;

        for (NextEffectCfg nextCfg : nextCfgs) {
            if (nextCfg == null) {
                continue;
            }

            int effectId = nextCfg.getEffectId();
            if (effectId <= 0) {
                continue;
            }

            EffectConfig cfg = cfgMgr.getEffectConfig(effectId);
            if (cfg == null) {
                continue;
            }

            SkillEffect effect = effectChain.getEffectFactory().createEffect(cfg, master, resolvedTargets, nowMillis);
            if (effect == null) {
                continue;
            }

            applyChainContext(effect, master, startSkillUnit, sourceSkill, chainPos, chainDir);

            if (dependedOwner != null && dependedOwnerCfg != null && dependedOwnerCfg.hasDepended(effectId)) {
                dependedOwner.addDependentEffect(effect);
            }

            List<Integer> selfDependedArr = nextCfg.getDependedArr();
            if (selfDependedArr != null && !selfDependedArr.isEmpty()) {
                dependedOwner = effect;
                dependedOwnerCfg = nextCfg;
            }

            effectChain.addEffect(effect, nowMillis, nextCfg.getDelayMs());
        }
    }

    public GameUnit resolveMasterAsHero(GameUnit master) {
        if (master == null) {
            return null;
        }
        if (gameUnitQueryService.isHero(master)) {
            return master;
        }

        GameUnit current = master;
        for (int i = 0; i < BattleEffectConsts.MAX_MASTER_HOPS; i++) {
            long fatherGuid = current.getMasterGuid();
            if (fatherGuid <= 0 || fatherGuid == current.getObjectId()) {
                break;
            }
            GameUnit next = unitSpace.getUnit(fatherGuid);
            if (next == null) {
                break;
            }
            if (gameUnitQueryService.isHero(next)) {
                return next;
            }
            current = next;
        }
        return master;
    }

    private void applyChainContext(SkillEffect effect,
        GameUnit master,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        effect.setStartSkillUnit(startSkillUnit);
        effect.setSourceSkill(sourceSkill);

        Position pos = chainPos;
        if (pos == null && startSkillUnit != null) {
            pos = gameObjectService.getPosition(startSkillUnit);
        }
        if (pos == null && master != null) {
            pos = gameObjectService.getPosition(master);
        }
        if (pos != null) {
            effect.setChainPos(pos);
        }

        Vector3 dir = chainDir;
        if (dir == null && master != null) {
            dir = gameObjectService.getDirection(master);
        }
        if (dir != null) {
            Vector3 normalizedDir = battleMathService.normalizeXZ(dir);
            effect.setChainDir(normalizedDir != null ? normalizedDir : dir);
        }
    }
}
