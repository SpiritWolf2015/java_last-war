package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.game.EffectType;

import java.util.HashMap;
import java.util.Map;

/**
 * 单位参数管理器
 * 对应C++中的CSSGUParameterMgr
 */
public class UnitParameterManager {
    private final Map<EffectType, Integer> parameters = new HashMap<>();
    
    public UnitParameterManager() {
        // 初始化默认参数
        parameters.put(EffectType.CUR_HP, 100);
        parameters.put(EffectType.MAX_HP, 100);
        parameters.put(EffectType.CUR_MP, 100);
        parameters.put(EffectType.MAX_MP, 100);
        parameters.put(EffectType.ATTACK_POWER, 10);
        parameters.put(EffectType.DEFENSE_POWER, 5);
        parameters.put(EffectType.MOVE_SPEED, 300);
    }
    
    /**
     * 获取参数值
     */
    public int getParameter(EffectType type) {
        return parameters.getOrDefault(type, 0);
    }
    
    /**
     * 设置参数值
     */
    public void setParameter(EffectType type, int value) {
        parameters.put(type, value);
        
        // 对于当前值，不能超过最大值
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
     * 修改参数值
     */
    public int changeParameter(EffectType type, int delta) {
        int currentValue = getParameter(type);
        int newValue = currentValue + delta;
        setParameter(type, newValue);
        return newValue - currentValue; // 返回实际变化量
    }
    
    /**
     * 复制参数
     */
    public void copyParameters(UnitParameterManager other) {
        parameters.clear();
        parameters.putAll(other.parameters);
    }
}