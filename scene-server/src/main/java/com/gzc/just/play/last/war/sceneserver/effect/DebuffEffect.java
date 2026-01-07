package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Debuff效果（减益效果）
 * 
 * 对应C++中的SSSkillEffect_Buf（减益部分）
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class DebuffEffect extends BuffEffect {
    
    private static final Logger log = LoggerFactory.getLogger(DebuffEffect.class);
    
    public DebuffEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
    }
    
    @Override
    protected void onBegin() {
        // Debuff通常应用到敌方目标
        for (GameUnit target : targets) {
            if (target != null && !target.isDead() && canApplyDebuffToTarget(target)) {
                applyDebuffToTarget(target);
            }
        }
    }
    
    @Override
    protected void onEnd() {
        super.onEnd();
        log.debug("Debuff效果结束: {}", config.getEffectName());
    }
    
    /**
     * 应用Debuff到目标
     */
    private void applyDebuffToTarget(GameUnit target) {
        // Debuff通常是负面效果，所以数值取负
        // 这里复用BuffEffect的逻辑，但是数值为负
        
        log.debug("Debuff应用到目标: {} -> {} ({})", 
                caster.getObjectId(), target.getObjectId(), config.getEffectName());
        
        // 可以在这里添加特殊的Debuff逻辑
        // 例如：眩晕、沉默、减速等控制效果
        applyControlEffects(target);
    }
    
    /**
     * 应用控制效果
     */
    private void applyControlEffects(GameUnit target) {
        // 根据效果名称或ID判断具体的控制类型
        String effectName = config.getEffectName().toLowerCase();
        
        if (effectName.contains("stun") || effectName.contains("眩晕")) {
            target.applyStun(config.getDuration());
        } else if (effectName.contains("silence") || effectName.contains("沉默")) {
            target.applySilence(config.getDuration());
        } else if (effectName.contains("slow") || effectName.contains("减速")) {
            target.applySlow(config.getDuration(), 0.5f); // 减速50%
        } else if (effectName.contains("root") || effectName.contains("定身")) {
            target.applyRoot(config.getDuration());
        } else if (effectName.contains("blind") || effectName.contains("致盲")) {
            target.applyBlind(config.getDuration());
        }
    }
    
    /**
     * 检查是否可以对目标应用Debuff
     */
    private boolean canApplyDebuffToTarget(GameUnit target) {
        // Debuff通常只能应用到敌方
        switch (config.getTargetType()) {
            case ENEMY:
                return caster.isEnemy(target);
            case ALL:
                return true;
            case ALLY:
            case SELF:
                // 通常不会给友方或自己加Debuff，除非是特殊技能
                return false;
            default:
                return false;
        }
    }
}