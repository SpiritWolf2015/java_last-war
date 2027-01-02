package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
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
 * 效果链与运行时工厂能力：效果添加、被动管理与四类 per-battle 工厂取用。
 */
public interface BattleEffectChainAccess {

    /** 返回本场能力域集合。 */
    BattleCapabilityBundle capabilityBundle();

    PassiveSkillManager getPassiveSkillManager();

    SightSystem getSightSystem();

    void addEffect(SkillEffect effect, long nowMillis);

    void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit, Skill sourceSkill);

    void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis,
        GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir);

    void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit);

    void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill);

    void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis, GameUnit startSkillUnit, Skill sourceSkill, Position chainPos, Vector3 chainDir);

    void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs, GameUnit caster, List<GameUnit> targets,
        long nowMillis);

    BattleUnitFactory getUnitFactory();

    BattleAiFactory getAiFactory();

    BattleEffectFactory getEffectFactory();

    UnitCapabilityProviderAccess capabilityProvider();
}
