package com.gzc.just.play.last.war.sceneserver.effect.factory;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffectFactory;

/**
 * 效果运行时工厂：承接各 effect / PassiveSkillInstance 的创建。
 *
 * <p>对齐 design D4：effect 与被动实例带运行时参数（config、caster、targets、时间）创建，
 * 构造器注入不适用；由本工厂对外暴露带运行时参数的创建方法。
 *
 * <p>阶段性说明：各 effect 的按配置分支创建逻辑仍由 {@link SkillEffectFactory} 静态实现承载，
 * 本工厂先统一创建入口，5.4 再把该实现整体迁入 per-battle 实例。
 *
 * <p>per-battle 实例：每场战斗一份，由 BattleSession 持有。
 */
public class BattleEffectFactory {

    /**
     * 按效果配置创建效果实例。
     *
     * @param config 效果配置
     * @param caster 施法者
     * @param targets 目标列表
     * @param currentTime 当前时间
     * @return 效果实例；配置不支持时返回 null
     */
    public SkillEffect createEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long currentTime) {
        return SkillEffectFactory.createEffect(config, caster, targets, currentTime);
    }

    /**
     * 创建被动技能实例。
     *
     * @param cfg 被动技能配置
     * @param session 本场战斗上下文
     * @return 被动技能实例
     */
    public PassiveSkillInstance createPassiveSkillInstance(PassiveSkillConfig cfg, BattleUnitContext session) {
        return new PassiveSkillInstance(cfg, session);
    }
}
