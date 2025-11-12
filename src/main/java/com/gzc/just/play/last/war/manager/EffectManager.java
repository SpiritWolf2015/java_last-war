package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.SkillEffectConfig;
import com.gzc.just.play.last.war.game.SkillEffect;
import com.gzc.just.play.last.war.game.GameUnit;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 效果管理器
 * 对应C++中的CSSEffectMgr
 */
public class EffectManager {
    private static final Logger logger = LoggerFactory.getLogger(EffectManager.class);
    
    private final BattleManager battleManager;
    private final Battle battle;
    
    private final Map<Integer, SkillEffect> effects = new ConcurrentHashMap<>();
    private int effectIdCounter = 0;
    
    public EffectManager(BattleManager battleManager, Battle battle) {
        this.battleManager = battleManager;
        this.battle = battle;
    }
    
    /**
     * 更新效果
     */
    public void update(long currentTime, long deltaTime) {
        // 更新所有效果
        effects.values().removeIf(effect -> {
            try {
                effect.update(currentTime);
                if (effect.isFinished()) {
                    effect.end();
                    return true; // 移除已结束的效果
                }
                return false;
            } catch (Exception e) {
                logger.error("Effect update error: effectId={}", effect.getId(), e);
                return true;
            }
        });
    }
    
    /**
     * 创建技能效果
     */
    public SkillEffect createSkillEffect(int skillEffectId, GameUnit caster, GameUnit target, 
                                       Vector3D position, Vector3D direction) {
        SkillEffectConfig config = BattleConfigManager.getSkillEffectConfig(skillEffectId);
        if (config == null) {
            logger.warn("SkillEffect config not found: id={}", skillEffectId);
            return null;
        }
        
        int effectId = generateEffectId();
        SkillEffect effect = new SkillEffect(effectId, config, caster, target, position, direction);
        
        effects.put(effectId, effect);
        effect.start(caster, target, position);
        
        return effect;
    }
    
    /**
     * 移除效果
     */
    public void removeEffect(int effectId) {
        SkillEffect effect = effects.remove(effectId);
        if (effect != null) {
            effect.end();
        }
    }
    
    /**
     * 清除所有效果
     */
    public void clearAllEffects() {
        effects.values().forEach(SkillEffect::end);
        effects.clear();
    }
    
    /**
     * 生成效果ID
     */
    private int generateEffectId() {
        return ++effectIdCounter;
    }
}