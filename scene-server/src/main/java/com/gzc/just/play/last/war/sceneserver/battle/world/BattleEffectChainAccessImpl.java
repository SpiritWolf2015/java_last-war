package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 效果链与被动管理能力承载者。
 *
 * <p>早构造、只依赖战斗根对象；运行期把能力方法委托回根对象，供单位对象图按能力域注入。
 */
public class BattleEffectChainAccessImpl implements BattleEffectChainAccess, InBattleService {

    private final BattleSession session;

    public BattleEffectChainAccessImpl(BattleSession session) {
        this.session = session;
    }

    @Override
    public PassiveSkillManager getPassiveSkillManager() {
        return session.getPassiveSkillManager();
    }

    @Override
    public SightSystem getSightSystem() {
        return session.getPartialGateway().getSightSystem();
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis) {
        session.addEffect(effect, nowMillis);
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        session.getCapabilityBundle().addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit);
    }

    @Override
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill) {
        session.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill);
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
        session.addEffectsFromCfg(effectIds,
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
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit);
    }

    @Override
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill) {
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill);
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
        session.addEffectsFromNextCfgs(nextCfgs,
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
        session.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis);
    }

    @Override
    public BattleUnitFactory getUnitFactory() {
        return session.getPartialGateway().getUnitFactory();
    }

    @Override
    public BattleAiFactory getAiFactory() {
        return session.getPartialGateway().getAiFactory();
    }

    @Override
    public BattleEffectFactory getEffectFactory() {
        return session.getPartialGateway().getEffectFactory();
    }

    @Override
    public UnitCapabilityProvider capabilityProvider() {
        return session.getCapabilityBundle().capabilityProvider();
    }
}
