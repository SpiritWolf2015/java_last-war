package com.gzc.just.play.last.war.sceneserver.buff;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.DebuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.PurificationType;
import com.gzc.just.play.last.war.sceneserver.config.ReplaceType;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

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

    private static final Logger LOGGER = LoggerFactory.getLogger(BuffManager.class);

    // 所属单位
    private final GameUnit owner;
    private final BattleEffectFactory effectFactory;

    // Buff列表（按类型分组）
    private final Map<BuffType, List<BuffInstance>> buffs = new HashMap<>();

    // Debuff列表（按类型分组）
    private final Map<DebuffType, List<BuffInstance>> debuffs = new HashMap<>();

    // 所有Buff实例（用于快速遍历）
    private final Map<Integer, BuffInstance> allBuffs = new HashMap<>();

    // Buff ID生成器
    private int nextBuffId = 1;

    public BuffManager(GameUnit owner) {
        this(owner, new BattleEffectFactory());
    }

    public BuffManager(GameUnit owner, BattleEffectFactory effectFactory) {
        this.owner = owner;
        this.effectFactory = effectFactory;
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
            removeBuff(buff.getBuffId(), currentTime);
        }

    }

    /**
     * 添加 Buff（对齐客户端 `NotifySkillModelBufEffect`）。
     * <p>
     * 注意：客户端会用 `rTime = pMsg.time / 1000.0f` 把 `time` 当成“剩余时间（毫秒）”。
     * 因此 Java 侧发送 `time` 时必须传 remainingMs。
     */
    public boolean addBuff(EffectConfig effectConfig, GameUnit caster, long currentTime) {
        return addBuff(effectConfig, caster, currentTime, null, null);
    }

    public boolean addBuff(EffectConfig effectConfig,
        GameUnit caster,
        long currentTime,
        GameUnit startSkillUnit,
        com.gzc.just.play.last.war.sceneserver.skill.Skill sourceSkill) {
        if (effectConfig == null || owner == null) {
            return false;
        }
        if (caster == null) {
            // 兜底：缺少施法者时，按 self 处理（至少保证客户端可展示/可移除）。
            caster = owner;
        }

        // 基础可加性检查（免疫等）
        if (!canAddBuff(effectConfig)) {
            return false;
        }
        BattleEffectChainAccess effectChain = GameUnitUtils.getSession(owner);
        BattleIdentityAccess identity = GameUnitUtils.getSession(owner);
        int modelId = effectConfig.getEffectId();

        // ==================== 对齐 C++ Buff 三种关系：互斥/覆盖/堆叠 ====================
        // 说明：以目标当前已存在的 Buff 列表为快照做判断，避免遍历时修改 allBuffs。
        List<BuffInstance> snapshot = new ArrayList<>(allBuffs.values());

        // 1) 互斥组：RejectId 相等 -> 新 buff 直接失效
        int rejectId = effectConfig.getRejectId();
        if (rejectId > 0) {
            for (BuffInstance b : snapshot) {
                if (b == null || b.getEffectConfig() == null) {
                    continue;
                }
                if (b.getEffectConfig().getRejectId() == rejectId) {
                    return false;
                }
            }
        }

        // 2) 覆盖组：ReplaceId 相等 -> 旧 buff SetExpired（让旧 buff 在 Update 里尽快结束）
        // 对齐 C++：命中覆盖组时只会命中/覆盖一个旧 buff（pReplaceBuf 单指针）。
        // 由于 Java 快照遍历无稳定顺序，这里使用“最新实例”近似 C++ 尾部命中语义。
        boolean hasReplaced = false;
        int replaceId = effectConfig.getReplaceId();
        if (replaceId > 0) {
            BuffInstance replaceCandidate = null;
            for (BuffInstance b : snapshot) {
                if (b == null || b.getEffectConfig() == null) {
                    continue;
                }
                if (b.getEffectConfig().getReplaceId() != replaceId) {
                    continue;
                }
                if (replaceCandidate == null
                    || b.getStartTime() > replaceCandidate.getStartTime()
                    || (b.getStartTime() == replaceCandidate.getStartTime()
                        && b.getBuffId() > replaceCandidate.getBuffId())) {
                    replaceCandidate = b;
                }
            }
            if (replaceCandidate != null) {
                replaceCandidate.setExpired(currentTime);
                hasReplaced = true;
            }
        }

        // 3) 同 Buff（模型 ID 相同）：仅当“未发生覆盖”时，按 ReplaceType 处理。
        // 注意：allBuffs 遍历顺序不稳定；这里必须做确定性选择，避免随机刷新到某个实例。
        java.util.List<BuffInstance> sameModel = new java.util.ArrayList<>();
        if (modelId > 0) {
            for (BuffInstance b : snapshot) {
                if (b != null && b.getEffectConfig() != null && b.getEffectConfig().getEffectId() == modelId) {
                    sameModel.add(b);
                }
            }
        } else {
            // modelId 不可用时，降级用类型+名称做匹配（仅用于本地默认配置/测试）。
            BuffInstance b = findFirstSameEffect(effectConfig);
            if (b != null) {
                sameModel.add(b);
            }
        }

        if (!hasReplaced && modelId > 0 && !sameModel.isEmpty()) {
            ReplaceType rt = effectConfig.getReplaceType();

            // 兼容旧字段：若 replaceType 未配置，则用 unique/stackable 推导最接近的语义。
            if (rt == null || rt == ReplaceType.NONE) {
                if (effectConfig.isUnique() || effectConfig.isStackable()) {
                    rt = ReplaceType.RESET;
                } else {
                    rt = ReplaceType.NONE;
                }
            }

            if (rt == ReplaceType.FORBID) {
                return false;
            }

            if (rt == ReplaceType.RESET) {
                int maxTimes = effectConfig.getReplaceTimes();
                if (maxTimes <= 0) {
                    // 兼容：优先用 maxStacks（否则至少 1）
                    maxTimes = effectConfig.isStackable() ? Math.max(1, effectConfig.getMaxStacks()) : 1;
                }

                // 选择“最新”的同 Buff 实例做叠层/刷新：更贴近 GetBufArr 的尾部追加语义，且可复现。
                BuffInstance newest = null;
                for (BuffInstance b : sameModel) {
                    if (b == null) {
                        continue;
                    }
                    if (newest == null) {
                        newest = b;
                        continue;
                    }
                    if (b.getStartTime() > newest.getStartTime()) {
                        newest = b;
                    } else if (b.getStartTime() == newest.getStartTime() && b.getBuffId() > newest.getBuffId()) {
                        newest = b;
                    }
                }

                if (newest != null) {
                    // 若层数未满：旧 buff AddRepeatEffect
                    newest.addRepeatEffect(maxTimes);

                    // 无论是否加层，都 ResetTime（刷新持续时间）
                    newest.refresh(currentTime);

                    // 第五阶段 child 对象化：刷新时由已注册的 `BuffSightObject` 向当前 watcher 统一重发 state=0。
                    if (effectChain != null) {
                        effectChain.getSightSystem().refreshBuffSightObject(newest, currentTime);
                    }

                    LOGGER.debug("Refreshed Buff of unit {}: {} (effectId={}, stacks={})",
                        owner.getObjectId(), effectConfig.getEffectName(), modelId, newest.getCurrentStacks());
                }
                return true;
            }

            if (rt == ReplaceType.SINGLE_CALCULATE) {
                // 对齐 C++：允许多个同 Buff 并存，但超过次数上限则新 buff 失效；replaceTimes==0 表示不限制。
                int maxTimes = effectConfig.getReplaceTimes();
                if (maxTimes > 0 && sameModel.size() >= maxTimes) {
                    return false;
                }
                // 允许并存：继续走“新建实例”流程
            }
        }

        // ==================== 创建新 Buff 实例 ====================

        // 生成实例 uniqueId（uint32，客户端用它作为 buff 实例 id）
        int instId = (identity != null) ? identity.nextUniqueEffectId() : nextBuffId++;

        // 创建 Buff 实例（使用 battle tick 的 currentTime 作为开始时间，避免 System.currentTimeMillis 带来的时间源不一致）
        BuffInstance buffInstance =
            effectFactory.createBuffInstance(instId, effectConfig, caster, owner, currentTime,
                startSkillUnit, sourceSkill);

        // 添加到管理器
        allBuffs.put(buffInstance.getBuffId(), buffInstance);

        if (effectConfig.isBuffEffect()) {
            List<BuffInstance> buffList = buffs.get(effectConfig.getBuffType());
            if (buffList == null) {
                buffList = new ArrayList<>();
                buffs.put(effectConfig.getBuffType(), buffList);
            }
            buffList.add(buffInstance);
        } else if (effectConfig.isDebuffEffect()) {
            List<BuffInstance> debuffList = debuffs.get(effectConfig.getDebuffType());
            if (debuffList == null) {
                debuffList = new ArrayList<>();
                debuffs.put(effectConfig.getDebuffType(), debuffList);
            }
            debuffList.add(buffInstance);
        }

        // 应用 Buff 效果
        buffInstance.apply();

        // 第五阶段 child 对象化：把 Buff 作为显式 child sight object 注册并立即对当前 watcher Appear。
        if (effectChain != null && modelId > 0) {
            effectChain.getSightSystem().registerBuffSightObject(buffInstance, currentTime);
        }

        LOGGER.debug("Added Buff to unit {}: {} (effectId={})", owner.getObjectId(), effectConfig.getEffectName(),
            modelId);
        return true;
    }

    /**
     * 移除 Buff。
     */
    public boolean removeBuff(int buffId) {
        return removeBuff(buffId, System.currentTimeMillis());
    }

    /**
     * 移除 Buff（使用 battle tick 时间源）。
     */
    public boolean removeBuff(int buffId, long currentTime) {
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

        // 第五阶段 child 对象化：先让 `BuffSightObject` 对当前 watcher Disappear，再做属性恢复。
        BattleEffectChainAccess effectChain = owner != null ? GameUnitUtils.getSession(owner) : null;
        int modelId = (config != null) ? config.getEffectId() : 0;
        if (effectChain != null && modelId > 0) {
            effectChain.getSightSystem().unregisterBuffSightObject(buff);
        }

        // 移除 Buff 效果（在 remove 内部触发 endModelList/卸载属性/状态等）
        buff.remove(currentTime);

        if (config != null) {
            LOGGER.debug("Removed Buff from unit {}: {} (effectId={})", owner.getObjectId(), config.getEffectName(),
                modelId);
        }
        return true;
    }

    /**
     * 移除指定类型的所有Buff
     */
    public void removeBuffsByType(BuffType buffType) {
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
    public void removeDebuffsByType(DebuffType debuffType) {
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
        if (hasBuffType(BuffType.IMMUNITY)) {
            return false;
        }

        // 唯一性由 addBuff 内部的 removeBuffsByEffect 处理（允许“刷新/替换”语义），这里不再拦截。
        return true;
    }

    /**
     * 驱散Buff
     */
    public int dispelBuffs(boolean positive, int maxCount) {
        return dispelBuffs(positive, maxCount, System.currentTimeMillis());
    }

    /**
     * 驱散Buff（使用 battle tick 时间源）。
     */
    public int dispelBuffs(boolean positive, int maxCount, long currentTime) {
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
            removeBuff(buff.getBuffId(), currentTime);
        }

        return toRemove.size();
    }

    /**
     * 净化/驱散（对齐 C++ `CSSSkillEffect_Purification`）：按配置维度移除 Buff。
     * <p>
     * 说明：
     * - 仅移除 `dispellable=true` 的 BuffInstance。
     * - `purificationMaxNum==0` 表示不限制数量。
     */
    public int purify(EffectConfig purifyCfg, long currentTime) {
        if (purifyCfg == null) {
            return 0;
        }

        PurificationType type = purifyCfg.getPurificationType();
        if (type == null || type == PurificationType.NONE) {
            return 0;
        }

        List<Integer> params = purifyCfg.getPurificationParameters();
        int maxCount = purifyCfg.getPurificationMaxNum();
        if (maxCount <= 0) {
            maxCount = Integer.MAX_VALUE;
        }

        final int effectCateMoveSpeed = 9;
        final int effectCateAttackSpeed = 10;

        List<BuffInstance> toRemove = new ArrayList<>();

        // 快照遍历：避免 removeBuff 修改 allBuffs 导致遍历异常
        for (BuffInstance buff : new ArrayList<>(allBuffs.values())) {
            if (buff == null || buff.getEffectConfig() == null) {
                continue;
            }
            if (!buff.getEffectConfig().isDispellable()) {
                continue;
            }

            EffectConfig bc = buff.getEffectConfig();
            boolean ifRemove = false;

            switch (type) {
                case BY_TYPE: {
                    int bt = (params != null && !params.isEmpty()) ? params.get(0) : 0;
                    // EBuffType: 1=Positive,2=Negative；0 视为“其他/不限制”
                    if (bt == 1) {
                        ifRemove = bc.isBuffEffect();
                    } else if (bt == 2) {
                        ifRemove = bc.isDebuffEffect();
                    } else {
                        ifRemove = bc.isBuffEffect() || bc.isDebuffEffect();
                    }
                    break;
                }
                case BY_ID: {
                    if (params == null || params.isEmpty()) {
                        ifRemove = false;
                    } else {
                        int modelId = bc.getEffectId();
                        for (Integer p : params) {
                            if (p != null && p > 0 && p == modelId) {
                                ifRemove = true;
                                break;
                            }
                        }
                    }
                    break;
                }
                case BY_EFFECT: {
                    int effectCate = (params != null && !params.isEmpty()) ? params.get(0) : 0;
                    if (effectCate > 0 && bc.getEffectCateCode() == effectCate) {
                        // 对齐 C++：移速/攻速的正向 buff（baseValue>=0）不净化
                        if (effectCate == effectCateMoveSpeed || effectCate == effectCateAttackSpeed) {
                            ifRemove = bc.getBaseValue() < 0;
                        } else {
                            ifRemove = true;
                        }
                    }
                    break;
                }
                default:
                    break;
            }

            if (ifRemove) {
                toRemove.add(buff);
                if (toRemove.size() >= maxCount) {
                    break;
                }
            }
        }

        for (BuffInstance b : toRemove) {
            removeBuff(b.getBuffId(), currentTime);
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
    public boolean hasBuffType(BuffType buffType) {
        List<BuffInstance> list = buffs.get(buffType);
        return list != null && !list.isEmpty();
    }

    /**
     * 检查是否有指定类型的Debuff
     */
    public boolean hasDebuffType(DebuffType debuffType) {
        List<BuffInstance> list = debuffs.get(debuffType);
        return list != null && !list.isEmpty();
    }

    /**
     * 获取指定类型的Buff数量
     */
    public int getBuffCount(BuffType buffType) {
        List<BuffInstance> list = buffs.get(buffType);
        return list != null ? list.size() : 0;
    }

    /**
     * 获取指定类型的Debuff数量
     */
    public int getDebuffCount(DebuffType debuffType) {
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
