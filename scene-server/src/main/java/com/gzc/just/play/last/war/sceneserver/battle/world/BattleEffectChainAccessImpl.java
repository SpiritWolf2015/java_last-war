package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 效果链与被动管理能力承载者。
 *
 * <p>早构造、不依赖战斗根对象；装配末尾由 BattleAssembler 一次性 bind 实际承载者，供单位对象图按能力域注入。
 */
@BattleScope
public class BattleEffectChainAccessImpl implements BattleEffectChainAccess, InBattleService {
    @Inject
    public BattleEffectChainAccessImpl() {
    }

    /** 效果链 facade。 */
    private BattleEffectChainFacade effectChainFacade;

    /** 单位能力发布承载者。 */
    private BattleCapabilityBundle capabilityBundle;

    /** 被动技能管理器。 */
    private PassiveSkillManager passiveSkillManager;

    /** 视野系统。 */
    private SightSystem sightSystem;

    /** 单位运行时工厂。 */
    private BattleUnitFactory unitFactory;

    /** AI 运行时工厂。 */
    private BattleAiFactory aiFactory;

    /** 效果运行时工厂。 */
    private BattleEffectFactory effectFactory;

    /** 由 BattleAssembler 在全部承载者构造完成后一次性注入。 */
    public void bindDependencies(BattleEffectChainFacade effectChainFacade,
        BattleCapabilityBundle capabilityBundle, PassiveSkillManager passiveSkillManager,
        SightSystem sightSystem, BattleUnitFactory unitFactory,
        BattleAiFactory aiFactory, BattleEffectFactory effectFactory) {
        this.effectChainFacade = effectChainFacade;
        this.capabilityBundle = capabilityBundle;
        this.passiveSkillManager = passiveSkillManager;
        this.sightSystem = sightSystem;
        this.unitFactory = unitFactory;
        this.aiFactory = aiFactory;
        this.effectFactory = effectFactory;
    }

    /** 覆盖效果链 facade；供后置装配与效果链录制注入共用。 */
    public void bindEffectChainFacade(BattleEffectChainFacade effectChainFacade) {
        this.effectChainFacade = effectChainFacade;
    }

    @Override
    public PassiveSkillManager getPassiveSkillManager() {
        return passiveSkillManager;
    }

    @Override
    public SightSystem getSightSystem() {
        return sightSystem;
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis) {
        capabilityBundle.addEffect(effect, nowMillis, -1);
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        capabilityBundle.addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
        effectChainFacade.addEffectsFromCfg(effectIds, caster, targets, nowMillis,
            null, null, null, null);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit) {
        effectChainFacade.addEffectsFromCfg(effectIds, caster, targets, nowMillis,
            startSkillUnit, null, null, null);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill) {
        effectChainFacade.addEffectsFromCfg(effectIds, caster, targets, nowMillis,
            startSkillUnit, sourceSkill, null, null);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        effectChainFacade.addEffectsFromCfg(effectIds,
            caster,
            targets,
            nowMillis,
            startSkillUnit,
            sourceSkill,
            chainPos,
            chainDir);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit) {
        effectChainFacade.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis,
            startSkillUnit, null, null, null);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill) {
        effectChainFacade.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis,
            startSkillUnit, sourceSkill, null, null);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        effectChainFacade.addEffectsFromNextCfgs(nextCfgs,
            caster,
            targets,
            nowMillis,
            startSkillUnit,
            sourceSkill,
            chainPos,
            chainDir);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis) {
        effectChainFacade.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis,
            null, null, null, null);
    }

    @Override
    public BattleUnitFactory getUnitFactory() {
        return unitFactory;
    }

    @Override
    public BattleAiFactory getAiFactory() {
        return aiFactory;
    }

    @Override
    public BattleEffectFactory getEffectFactory() {
        return effectFactory;
    }

    @Override
    public UnitCapabilityProviderAccess capabilityProvider() {
        return capabilityBundle.capabilityProvider();
    }

    @Override
    public BattleCapabilityBundle capabilityBundle() {
        return capabilityBundle;
    }
}
