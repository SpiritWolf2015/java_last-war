package com.gzc.just.play.last.war.sceneserver.skill.factory;

import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * 技能运行时工厂：承接 {@link Skill} 的创建。
 *
 * <p>对齐 design D4：Skill 带运行时参数（配置、施法者）创建，构造器注入不适用；
 * 由本工厂对外暴露带运行时参数的创建方法。调用方 SHALL NOT 再直接 new Skill。
 *
 * <p>per-battle 实例：每场战斗一份，由 BattleSession 持有，后续阶段迁入 BattleComponent 图。
 */
public class BattleSkillFactory {
    private final BattleEffectFactory effectFactory;

    public BattleSkillFactory(BattleEffectFactory effectFactory) {
        this.effectFactory = effectFactory;
    }

    /**
     * 创建技能实例。
     *
     * @param config 技能配置
     * @param caster 施法者
     * @return 技能实例
     */
    public Skill createSkill(SkillConfig config, GameUnit caster) {
                return new Skill(config, caster, effectFactory, effectFactory.capabilityProvider(),
            effectFactory.accessFallback());
    }
}
