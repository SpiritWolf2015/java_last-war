package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.game.EffectType;

import java.util.HashMap;
import java.util.Map;

/**
 * åä½åæ°ç®¡çå?
 * å¯¹åºC++ä¸­çCSSGUParameterMgr
 */
public class UnitParameterManager {
    private final Map<EffectType, Integer> parameters = new HashMap<>();
    
    public UnitParameterManager() {
        // åå§åé»è®¤åæ?
        parameters.put(EffectType.CUR_HP, 100);
        parameters.put(EffectType.MAX_HP, 100);
        parameters.put(EffectType.CUR_MP, 100);
        parameters.put(EffectType.MAX_MP, 100);
        parameters.put(EffectType.ATTACK_POWER, 10);
        parameters.put(EffectType.DEFENSE_POWER, 5);
        parameters.put(EffectType.MOVE_SPEED, 300);
    }
    
    /**
     * è·ååæ°å?
     */
    public int getParameter(EffectType type) {
        return parameters.getOrDefault(type, 0);
    }
    
    /**
     * è®¾ç½®åæ°å?
     */
    public void setParameter(EffectType type, int value) {
        parameters.put(type, value);
        
        // å¯¹äºå½åå¼ï¼ä¸è½è¶è¿æå¤§å?
        if (type == EffectType.CUR_HP) {
            int maxHp = getParameter(EffectType.MAX_HP);
            parameters.put(EffectType.CUR_HP, Math.min(value, maxHp));
        }
        
        if (type == EffectType.CUR_MP) {
            int maxMp = getParameter(EffectType.MAX_MP);
            parameters.put(EffectType.CUR_MP, Math.min(value, maxMp));
        }
    }
    
    /**
     * ä¿®æ¹åæ°å?
     */
    public int changeParameter(EffectType type, int delta) {
        int currentValue = getParameter(type);
        int newValue = currentValue + delta;
        setParameter(type, newValue);
        return newValue - currentValue; // è¿åå®éååé?
    }
    
    /**
     * å¤å¶åæ°
     */
    public void copyParameters(UnitParameterManager other) {
        parameters.clear();
        parameters.putAll(other.parameters);
    }
}
