package com.gzc.just.play.last.war.sceneserver.buff;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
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
        // 更新所有 Buff：update 返回 false 才表示需要移除
        List<BuffInstance> expiredBuffs = new ArrayList<>();

        for (BuffInstance buff : allBuffs.values()) {
            if (!buff.update(currentTime, tickSpan)) {
                expiredBuffs.add(buff);
            }
        }

        // 移除过期的 Buff
        for (BuffInstance buff : expiredBuffs) {
            removeBuff(buff.getBuffId());
        }
    }
    
    /**
     * 添加 Buff（对齐客户端 `NotifySkillModelBufEffect`）。
     * <p>
     * 注意：客户端会用 `rTime = pMsg.time / 1000.0f` 把 `time` 当成“剩余时间（毫秒）”。
     * 因此 Java 侧发送 `time` 时必须传 remainingMs。
     */
    public boolean addBuff(EffectConfig effectConfig, GameUnit caster, long currentTime) {
        if (effectConfig == null || owner == null) {
            return false;
        }
        if (caster == null) {
            // 兜底：缺少施法者时，按 self 处理（至少保证客户端可展示/可移除）。
            caster = owner;
        }

        // 检查是否可以添加
        if (!canAddBuff(effectConfig)) {
            return false;
        }

        BattleSession session = BattleSession.getSessionByUnitId(owner.getObjectId());
        int modelId = effectConfig.getEffectId();

        // Unique/Stackable：优先刷新已有实例（更接近 C++ ReplaceType_Reset 的语义）。
        BuffInstance existed = findFirstSameEffect(effectConfig);
        if (existed != null && (effectConfig.isUnique() || effectConfig.isStackable())) {
            if (effectConfig.isStackable()) {
                existed.addStack();
            }
            existed.refresh(currentTime);

            // 客户端不支持“刷新剩余时间”的增量更新：用 remove+add 组合模拟刷新 UI。
            if (session != null && modelId > 0) {
                int remainMs = existed.getRemainingTimeMsInt(currentTime);
                session.notifyBuffEffect(caster.getObjectId(), owner.getObjectId(), modelId, existed.getBuffId(), remainMs, 1);
                session.notifyBuffEffect(caster.getObjectId(), owner.getObjectId(), modelId, existed.getBuffId(), remainMs, 0);
            }

            log.debug("刷新单位 {} Buff: {} (effectId={}, stacks={})",
                    owner.getObjectId(), effectConfig.getEffectName(), modelId, existed.getCurrentStacks());
            return true;
        }

        // 生成实例 uniqueId（uint32，客户端用它作为 buff 实例 id）
        int instId = (session != null)
                ? (int) (session.nextUniqueEffectId() & 0xffffffffL)
                : nextBuffId++;
        if (instId == 0) {
            instId = nextBuffId++;
        }

        // Unique：若已有同效果实例，先移除旧的（确保客户端效果不会叠上去）。
        if (effectConfig.isUnique() && existed != null) {
            removeBuff(existed.getBuffId());
        }

        // 创建 Buff 实例（使用 battle tick 的 currentTime 作为开始时间，避免 System.currentTimeMillis 带来的时间源不一致）
        BuffInstance buffInstance = new BuffInstance(instId, effectConfig, caster, owner, currentTime);

        // 添加到管理器
        allBuffs.put(buffInstance.getBuffId(), buffInstance);

        if (effectConfig.isBuffEffect()) {
            buffs.computeIfAbsent(effectConfig.getBuffType(), k -> new ArrayList<>()).add(buffInstance);
        } else if (effectConfig.isDebuffEffect()) {
            debuffs.computeIfAbsent(effectConfig.getDebuffType(), k -> new ArrayList<>()).add(buffInstance);
        }

        // 应用 Buff 效果
        buffInstance.apply();

        // 通知客户端（AOI 定向发送：跟随 target 可见性）
        if (session != null && modelId > 0) {
            int remainMs = buffInstance.getRemainingTimeMsInt(currentTime);
            session.notifyBuffEffect(caster.getObjectId(), owner.getObjectId(), modelId, buffInstance.getBuffId(), remainMs, 0);
        }

        log.debug("为单位 {} 添加了Buff: {} (effectId={})", owner.getObjectId(), effectConfig.getEffectName(), modelId);
        return true;
    }

    /**
     * 移除 Buff。
     */
    public boolean removeBuff(int buffId) {
        BuffInstance buff = allBuffs.remove(buffId);
        if (buff == null) {
            return false;
        }

        // 从分类列表中移除
        EffectConfig config = buff.getEffectConfig();
        if (config != null) {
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
        }

        // 通知客户端移除（先发协议再做属性恢复，避免客户端先收到又被下一帧覆盖）
        BattleSession session = BattleSession.getSessionByUnitId(owner != null ? owner.getObjectId() : 0);
        int modelId = (config != null) ? config.getEffectId() : 0;
        if (session != null && modelId > 0) {
            long casterGuid = (buff.getCaster() != null) ? buff.getCaster().getObjectId() : 0L;
            session.notifyBuffEffect(casterGuid, owner.getObjectId(), modelId, buff.getBuffId(), 0, 1);
        }

        // 移除 Buff 效果
        buff.remove();

        if (config != null) {
            log.debug("从单位 {} 移除了Buff: {} (effectId={})", owner.getObjectId(), config.getEffectName(), modelId);
        }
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
     * 查找“同一个效果模型”的首个 Buff 实例。
     * <p>
     * 对齐 C++：同一模型的 Buff 需要支持刷新/叠层处理。
     */
    private BuffInstance findFirstSameEffect(EffectConfig effectConfig) {
        if (effectConfig == null) {
            return null;
        }

        int modelId = effectConfig.getEffectId();
        for (BuffInstance buff : allBuffs.values()) {
            if (buff == null) {
                continue;
            }
            EffectConfig cfg = buff.getEffectConfig();
            if (cfg == null) {
                continue;
            }

            if (modelId > 0 && cfg.getEffectId() == modelId) {
                return buff;
            }

            // modelId 不可用时，降级用类型+名称做匹配（仅用于本地默认配置/测试）。
            if (modelId <= 0) {
                boolean sameType = cfg.getEffectType() == effectConfig.getEffectType();
                boolean sameBuffType = cfg.getBuffType() == effectConfig.getBuffType();
                boolean sameDebuffType = cfg.getDebuffType() == effectConfig.getDebuffType();
                boolean sameName = Objects.equals(cfg.getEffectName(), effectConfig.getEffectName());
                if (sameType && sameBuffType && sameDebuffType && sameName) {
                    return buff;
                }
            }
        }
        return null;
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
        
        // 唯一性由 addBuff 内部的 removeBuffsByEffect 处理（允许“刷新/替换”语义），这里不再拦截。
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