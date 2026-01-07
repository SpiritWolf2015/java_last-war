package com.gzc.just.play.last.war.sceneserver.buff;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Buff/Debuff管理器
 * 
 * 负责管理单位身上的所有Buff和Debuff效果
 * 对应C++中的SSBuffMgr
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class BuffManager {
    
    private static final Logger log = LoggerFactory.getLogger(BuffManager.class);
    
    // 所属单位
    private final GameUnit owner;
    
    // Buff列表（按类型分组）
    private final Map<EffectConfig.BuffType, List<BuffInstance>> buffs = new ConcurrentHashMap<>();
    
    // Debuff列表（按类型分组）
    private final Map<EffectConfig.DebuffType, List<BuffInstance>> debuffs = new ConcurrentHashMap<>();
    
    // 所有Buff实例（用于快速遍历）
    private final Map<Integer, BuffInstance> allBuffs = new ConcurrentHashMap<>();
    
    // Buff ID生成器
    private int nextBuffId = 1;
    
    public BuffManager(GameUnit owner) {
        this.owner = owner;
    }
    
    /**
     * 心跳更新
     */
    public void heartBeat(long currentTime, int tickSpan) {
        // 更新所有Buff
        List<BuffInstance> expiredBuffs = new ArrayList<>();
        
        for (BuffInstance buff : allBuffs.values()) {
            if (buff.update(currentTime, tickSpan)) {
                expiredBuffs.add(buff);
            }
        }
        
        // 移除过期的Buff
        for (BuffInstance buff : expiredBuffs) {
            removeBuff(buff.getBuffId());
        }
    }
    
    /**
     * 添加Buff
     */
    public boolean addBuff(EffectConfig effectConfig, GameUnit caster, long currentTime) {
        if (effectConfig == null || caster == null) {
            return false;
        }
        
        // 检查是否可以添加
        if (!canAddBuff(effectConfig)) {
            return false;
        }
        
        // 创建Buff实例
        BuffInstance buffInstance = new BuffInstance(
            nextBuffId++, effectConfig, caster, owner
        );
        
        // 处理唯一性和叠加规则
        if (effectConfig.isUnique()) {
            removeBuffsByEffect(effectConfig);
        } else if (effectConfig.isStackable()) {
            handleStackableBuff(buffInstance);
        }
        
        // 添加到管理器
        allBuffs.put(buffInstance.getBuffId(), buffInstance);
        
        if (effectConfig.isBuffEffect()) {
            buffs.computeIfAbsent(effectConfig.getBuffType(), k -> new ArrayList<>()).add(buffInstance);
        } else if (effectConfig.isDebuffEffect()) {
            debuffs.computeIfAbsent(effectConfig.getDebuffType(), k -> new ArrayList<>()).add(buffInstance);
        }
        
        // 应用Buff效果
        buffInstance.apply();
        
        log.debug("为单位 {} 添加了Buff: {}", owner.getObjectId(), effectConfig.getEffectName());
        return true;
    }
    
    /**
     * 移除Buff
     */
    public boolean removeBuff(int buffId) {
        BuffInstance buff = allBuffs.remove(buffId);
        if (buff == null) {
            return false;
        }
        
        // 从分类列表中移除
        EffectConfig config = buff.getEffectConfig();
        if (config.isBuffEffect()) {
            List<BuffInstance> list = buffs.get(config.getBuffType());
            if (list != null) {
                list.remove(buff);
                if (list.isEmpty()) {
                    buffs.remove(config.getBuffType());
                }
            }
        } else if (config.isDebuffEffect()) {
            List<BuffInstance> list = debuffs.get(config.getDebuffType());
            if (list != null) {
                list.remove(buff);
                if (list.isEmpty()) {
                    debuffs.remove(config.getDebuffType());
                }
            }
        }
        
        // 移除Buff效果
        buff.remove();
        
        log.debug("从单位 {} 移除了Buff: {}", owner.getObjectId(), config.getEffectName());
        return true;
    }
    
    /**
     * 移除指定类型的所有Buff
     */
    public void removeBuffsByType(EffectConfig.BuffType buffType) {
        List<BuffInstance> list = buffs.get(buffType);
        if (list != null) {
            List<BuffInstance> toRemove = new ArrayList<>(list);
            for (BuffInstance buff : toRemove) {
                removeBuff(buff.getBuffId());
            }
        }
    }
    
    /**
     * 移除指定类型的所有Debuff
     */
    public void removeDebuffsByType(EffectConfig.DebuffType debuffType) {
        List<BuffInstance> list = debuffs.get(debuffType);
        if (list != null) {
            List<BuffInstance> toRemove = new ArrayList<>(list);
            for (BuffInstance buff : toRemove) {
                removeBuff(buff.getBuffId());
            }
        }
    }
    
    /**
     * 移除相同效果的Buff
     */
    private void removeBuffsByEffect(EffectConfig effectConfig) {
        List<BuffInstance> toRemove = new ArrayList<>();
        
        for (BuffInstance buff : allBuffs.values()) {
            if (buff.getEffectConfig().getEffectId() == effectConfig.getEffectId()) {
                toRemove.add(buff);
            }
        }
        
        for (BuffInstance buff : toRemove) {
            removeBuff(buff.getBuffId());
        }
    }
    
    /**
     * 处理可叠加的Buff
     */
    private void handleStackableBuff(BuffInstance newBuff) {
        EffectConfig config = newBuff.getEffectConfig();
        int currentStacks = 0;
        
        // 计算当前叠加层数
        for (BuffInstance buff : allBuffs.values()) {
            if (buff.getEffectConfig().getEffectId() == config.getEffectId()) {
                currentStacks++;
            }
        }
        
        // 如果超过最大叠加数，移除最早的
        if (currentStacks >= config.getMaxStacks()) {
            BuffInstance oldestBuff = null;
            long oldestTime = Long.MAX_VALUE;
            
            for (BuffInstance buff : allBuffs.values()) {
                if (buff.getEffectConfig().getEffectId() == config.getEffectId() &&
                    buff.getStartTime() < oldestTime) {
                    oldestTime = buff.getStartTime();
                    oldestBuff = buff;
                }
            }
            
            if (oldestBuff != null) {
                removeBuff(oldestBuff.getBuffId());
            }
        }
    }
    
    /**
     * 检查是否可以添加Buff
     */
    private boolean canAddBuff(EffectConfig effectConfig) {
        // 检查免疫状态
        if (hasBuffType(EffectConfig.BuffType.IMMUNITY)) {
            return false;
        }
        
        // 检查是否已有相同的唯一Buff
        if (effectConfig.isUnique()) {
            for (BuffInstance buff : allBuffs.values()) {
                if (buff.getEffectConfig().getEffectId() == effectConfig.getEffectId()) {
                    return false;
                }
            }
        }
        
        return true;
    }
    
    /**
     * 驱散Buff
     */
    public int dispelBuffs(boolean positive, int maxCount) {
        List<BuffInstance> toRemove = new ArrayList<>();
        
        for (BuffInstance buff : allBuffs.values()) {
            if (!buff.getEffectConfig().isDispellable()) {
                continue;
            }
            
            boolean isBuff = buff.getEffectConfig().isBuffEffect();
            if ((positive && isBuff) || (!positive && !isBuff)) {
                toRemove.add(buff);
                if (toRemove.size() >= maxCount) {
                    break;
                }
            }
        }
        
        for (BuffInstance buff : toRemove) {
            removeBuff(buff.getBuffId());
        }
        
        return toRemove.size();
    }
    
    /**
     * 清除所有Buff
     */
    public void clearAllBuffs() {
        List<BuffInstance> toRemove = new ArrayList<>(allBuffs.values());
        for (BuffInstance buff : toRemove) {
            removeBuff(buff.getBuffId());
        }
    }
    
    /**
     * 检查是否有指定类型的Buff
     */
    public boolean hasBuffType(EffectConfig.BuffType buffType) {
        List<BuffInstance> list = buffs.get(buffType);
        return list != null && !list.isEmpty();
    }
    
    /**
     * 检查是否有指定类型的Debuff
     */
    public boolean hasDebuffType(EffectConfig.DebuffType debuffType) {
        List<BuffInstance> list = debuffs.get(debuffType);
        return list != null && !list.isEmpty();
    }
    
    /**
     * 获取指定类型的Buff数量
     */
    public int getBuffCount(EffectConfig.BuffType buffType) {
        List<BuffInstance> list = buffs.get(buffType);
        return list != null ? list.size() : 0;
    }
    
    /**
     * 获取指定类型的Debuff数量
     */
    public int getDebuffCount(EffectConfig.DebuffType debuffType) {
        List<BuffInstance> list = debuffs.get(debuffType);
        return list != null ? list.size() : 0;
    }
    
    /**
     * 获取所有Buff实例
     */
    public Collection<BuffInstance> getAllBuffs() {
        return new ArrayList<>(allBuffs.values());
    }
    
    /**
     * 获取Buff总数
     */
    public int getTotalBuffCount() {
        return allBuffs.size();
    }
    
    /**
     * 获取所有者
     */
    public GameUnit getOwner() {
        return owner;
    }
}