package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.effect.HealEffect;
import com.gzc.just.play.last.war.sceneserver.effect.BuffEffect;
import com.gzc.just.play.last.war.sceneserver.effect.DebuffEffect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 技能效果工厂类
 * 
 * 根据效果配置创建对应的效果实例
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class SkillEffectFactory {
    
    private static final Logger log = LoggerFactory.getLogger(SkillEffectFactory.class);
    
    /**
     * 创建技能效果
     */
    public static SkillEffect createEffect(EffectConfig config, GameUnit caster, 
                                         List<GameUnit> targets, long currentTime) {
        if (config == null || caster == null || targets == null) {
            return null;
        }
        
        try {
            switch (config.getEffectType()) {
                case DAMAGE:
                    return new DamageEffect(config, caster, targets, currentTime);
                    
                case HEAL:
                    return new HealEffect(config, caster, targets, currentTime);
                    
                case BUFF:
                    return new BuffEffect(config, caster, targets, currentTime);
                    
                case DEBUFF:
                    return new DebuffEffect(config, caster, targets, currentTime);
                    
                case CONTROL:
                    // TODO: 实现控制效果
                    log.warn("控制效果暂未实现: {}", config.getEffectName());
                    return null;
                    
                case SUMMON:
                    // TODO: 实现召唤效果
                    log.warn("召唤效果暂未实现: {}", config.getEffectName());
                    return null;
                    
                case TELEPORT:
                    // TODO: 实现传送效果
                    log.warn("传送效果暂未实现: {}", config.getEffectName());
                    return null;
                    
                case SHIELD:
                    // TODO: 实现护盾效果
                    log.warn("护盾效果暂未实现: {}", config.getEffectName());
                    return null;
                    
                default:
                    log.warn("未知的效果类型: {}", config.getEffectType());
                    return null;
            }
        } catch (Exception e) {
            log.error("创建技能效果失败: effectId={}, effectName={}", 
                    config.getEffectId(), config.getEffectName(), e);
            return null;
        }
    }
}