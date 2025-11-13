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
 * ææç®¡çå?
 * å¯¹åºC++ä¸­çCSSEffectMgr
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
     * æ´æ°ææ
     */
    public void update(long currentTime, long deltaTime) {
        // æ´æ°ææææ?
        effects.values().removeIf(effect -> {
            try {
                effect.update(currentTime);
                if (effect.isFinished()) {
                    effect.end();
                    return true; // ç§»é¤å·²ç»æçææ
                }
                return false;
            } catch (Exception e) {
                logger.error("Effect update error: effectId={}", effect.getId(), e);
                return true;
            }
        });
    }
    
    /**
     * åå»ºæè½ææ?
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
     * ç§»é¤ææ
     */
    public void removeEffect(int effectId) {
        SkillEffect effect = effects.remove(effectId);
        if (effect != null) {
            effect.end();
        }
    }
    
    /**
     * æ¸é¤ææææ?
     */
    public void clearAllEffects() {
        effects.values().forEach(SkillEffect::end);
        effects.clear();
    }
    
    /**
     * çæææID
     */
    private int generateEffectId() {
        return ++effectIdCounter;
    }
}
