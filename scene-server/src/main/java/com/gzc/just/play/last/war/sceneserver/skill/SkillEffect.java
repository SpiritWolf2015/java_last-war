package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PositionService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;

/**
 * 技能效果基类
 *
 * 对应C++中的CSSSkillEffect
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public abstract class SkillEffect implements InBattleService, MoveHolder {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameObjectService gameObjectService = new GameObjectService();

    private final CampRelationService campRelationService = new CampRelationService();

    private final PositionService positionService = new PositionService();

    protected EffectConfig config;          // 效果配置

    protected GameUnit caster;              // 施法者

    protected List<GameUnit> targets;       // 目标列表

    protected long startTime;               // 开始时间

    protected boolean active;               // 是否活跃

    /**
     * 触发该效果的“源技能”（可能为空）。
     * <p>
     * 用于对齐 C++ 中“技能上下文（普攻/技能）影响被动触发类型”的语义。
     */
    protected Skill sourceSkill;

    /**
     * 对齐 C++ m_pcStartSkillGU：上一层传入的“技能开始对象”。
     * <p>
     * 常用于投射物/回旋镖等效果决定起点。
     */
    protected GameUnit startSkillUnit;

    /**
     * 对齐 C++ `m_cPos/m_cDir`：本效果实例展开链路时使用的位置/方向快照。
     * <p>
     * 说明：C++ `AddEffectsFromCfg` 会把调用方传入的 pos/dir 固化到每个效果实例上，
     * 即使该效果有 delay（waiting 队列），也应在 Begin 时使用“当时的 pos/dir”，而不是 Begin 时刻的单位当前位置。
     */
    protected Position chainPos;

    protected Vector3 chainDir;

    /** 显式绑定的效果链能力：优先于 `caster.getSession()` 回退，只提供链式展开所需能力。 */
    protected BattleEffectChainAccess effectChain;

    /** 对齐 C++ m_un32UniqueID：效果实例唯一 ID（同 battle 内递增即可）。 */
    protected long uniqueId;

    /** 对齐 C++ IsForceStop：被依赖者结束时，依赖者会被强制停止。 */
    protected boolean forceStop;

    /**
     * 是否抑制 End 阶段的链式效果触发。
     * <p>
     * 用于对齐 C++ MoveEffect 等“被打断/提前在 Begin 里已触发后续链”的边界：
     * - 被打断：不触发 endModelList
     * - Begin 已手动触发：避免 end() 再触发一次
     */
    protected boolean suppressEndNextEffects;

    /** 对齐 C++ m_lDependEffect：本效果“被依赖者”要停止的依赖者列表。 */
    protected final List<SkillEffect> dependentEffects = new ArrayList<>();

    public SkillEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.startTime = startTime;
        this.active = false;
        this.uniqueId = 0;
        this.forceStop = false;
    }

    /**
     * 上一次 update 的时间戳（battle tick 时间源）。
     * <p>
     * 用于 end 阶段触发链式效果时，提供一个尽量合理的 "now"。
     */
    protected long lastUpdateTimeMillis;

    /**
     * 开始效果
     */
    public void begin() {
        if (!active && !forceStop) {
            active = true;
            lastUpdateTimeMillis = startTime;
            onBegin();

            // 对齐 C++ AddEffectsFromCfg：Begin 时触发 startModelList。
            if (config != null && config.getStartNextEffects() != null && !config.getStartNextEffects().isEmpty()) {
                triggerNextEffectCfgs(config.getStartNextEffects(), targets, startTime, startSkillUnit);
            } else {
                triggerNextEffects(config != null ? config.getStartNextEffectIds() : null, targets, startTime,
                    startSkillUnit);
            }

            if (sourceSkill != null && isUsingSkillEffect()) {
                sourceSkill.registerUsingEffect(this);
            }
        }
    }

    /**
     * 更新效果
     * @param currentTime 当前时间
     * @param tickSpan 时间间隔
     * @return true表示效果应该被移除
     */
    public boolean update(long currentTime, int tickSpan) {
        if (forceStop) {
            return true;
        }
        if (!active) {
            return true;
        }

        lastUpdateTimeMillis = currentTime;
        return onUpdate(currentTime, tickSpan);
    }

    /**
     * 绑定本场战斗的能力视图：基类只保留效果链能力，飞行效果子类覆写并保存另外 4 项。
     *
     * @param effectChain 效果链与被动管理能力
     * @param identity 战斗运行态与随机源能力
     * @param outbound 出站广播能力
     * @param unitLookup 单位查询能力
     * @param notifyGateway 通知能力
     */
    public void bindBattleContext(BattleEffectChainAccess effectChain, BattleIdentityAccess identity,
        BattleOutboundGateway outbound, BattleUnitLookup unitLookup, BattleNotifyGateway notifyGateway) {
        this.effectChain = effectChain;
    }

    /** 取效果链能力：优先显式绑定，回退到施法者所属战斗的聚合契约（向上转型）。 */
    protected BattleEffectChainAccess resolveEffectChain() {
        if (effectChain != null) {
            return effectChain;
        }
        if (caster == null) {
            return null;
        }
        return gameUnitQueryService.getEffectChain(caster);
    }

    /**
     * 结束效果
     */
    public void end() {
        if (active) {
            active = false;
            long nowMillis = lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime;

            // 对齐 C++ StopDependedEffect：
            // - 正常结束：先停止依赖者（只停一层）。
            // - ForceStop：不联动停止依赖者（避免级联停链）。
            if (!forceStop) {
                stopDependentEffects();
            }
            onEnd();

            // 被依赖强停/主动抑制：不触发 endModelList，避免“被动中断仍链式触发”。
            if (!forceStop && !suppressEndNextEffects) {
                // 对齐 C++ AddEffectsFromCfg：End 时触发 endModelList。
                if (config != null && config.getEndNextEffects() != null && !config.getEndNextEffects().isEmpty()) {
                    triggerNextEffectCfgs(config.getEndNextEffects(), targets, nowMillis, startSkillUnit);
                } else {
                    triggerNextEffects(config != null ? config.getEndNextEffectIds() : null, targets, nowMillis,
                        startSkillUnit);
                }

            }

            if (sourceSkill != null) {
                sourceSkill.unregisterUsingEffect(this);
            }
        }
    }

    /**
     * 触发“命中链”效果（用于 Damage/Heal 等结算型效果）。
     * <p>
     * 对齐 C++：
     * - 命中（即使 0 伤害/非伤害）也应先触发“命中类被动（Attack/SkillAttack/Attacked）”，再展开 hitNextEffects。
     */
    protected void triggerHitNextEffects(GameUnit hitTarget, long nowMillis) {
        if (hitTarget == null) {
            return;
        }

        triggerHitPassive(hitTarget, nowMillis);

        if (caster == null) {
            return;
        }

        BattleEffectChainAccess session = resolveEffectChain();
        if (session == null) {
            return;
        }

        // 对齐 C++ AddEffectsFromCfg：命中链展开时，pos/dir 应使用“命中瞬间”的上下文（通常以命中目标为中心）。
        Position hp = gameObjectService.getPosition(hitTarget);
        Position hitPosSnap = (hp != null) ? new Position(hp.getX(), hp.getY(), hp.getZ()) : null;

        Vector3 hitDirSnap = null;
        Position cp = gameObjectService.getPosition(caster);
        if (cp != null && hp != null) {
            Vector3 d = positionService.directionTo(cp, hp);
            // 只保留 XZ 方向，避免 y 轴扰动。
            hitDirSnap = new Vector3(d.getX(), 0.0, d.getZ());
        }
        if (hitDirSnap == null) {
            hitDirSnap = chainDir != null ? new Vector3(chainDir.getX(), chainDir.getY(), chainDir.getZ()) : null;
        }

        // 对齐 C++：命中后触发链时，把 startSkillUnit 视为本次命中的目标。
        List<GameUnit> singleton = java.util.Collections.singletonList(hitTarget);

        if (config != null && config.getHitNextEffects() != null && !config.getHitNextEffects().isEmpty()) {
            session.addEffectsFromNextCfgs(config.getHitNextEffects(), caster, singleton, nowMillis, hitTarget,
                sourceSkill, hitPosSnap, hitDirSnap);
            return;
        }

        List<Integer> ids = config != null ? config.getHitNextEffectIds() : null;
        if (ids == null || ids.isEmpty()) {
            return;
        }
        session.addEffectsFromCfg(ids, caster, singleton, nowMillis, hitTarget, sourceSkill, hitPosSnap, hitDirSnap);
    }

    /**
     * 对齐 C++ `OnSkillHitTarget`：
     * - 仅“非普攻技能命中”触发 `SKILL_ATTACK`（攻击者）
     * - `ATTACK` 在技能释放前触发（`Skill.createSkillEffects`）
     * - `ATTACKED` 在普攻伤害结算前触发（`DamageEffect.applyDamage`）
     *
     * <p>注意：仅对“敌对命中”触发，避免治疗/增益类效果误触发攻击被动。
     */
    protected void triggerHitPassive(GameUnit hitTarget, long nowMillis) {
        if (caster == null || hitTarget == null) {
            return;
        }

        if (!campRelationService.isEnemy(caster, hitTarget)) {
            return;
        }

        BattleEffectChainAccess session = resolveEffectChain();
        if (session == null) {
            return;
        }

        PassiveSkillManager pm = session.getPassiveSkillManager();
        if (pm == null) {
            return;
        }

        boolean normalAttack = sourceSkill != null && sourceSkill.getSkillType() == SkillType.NORMAL_ATTACK;
        if (!normalAttack) {
            pm.trigger(caster, PassiveSkillTriggerType.SKILL_ATTACK, hitTarget, 0, 0, 0, nowMillis);
        }
    }

    protected void triggerNextEffects(List<Integer> effectIds, List<GameUnit> nextTargets, long nowMillis) {
        triggerNextEffects(effectIds, nextTargets, nowMillis, null);
    }

    protected void triggerNextEffects(List<Integer> effectIds, List<GameUnit> nextTargets, long nowMillis,
        GameUnit nextStartSkillUnit) {
        if (effectIds == null || effectIds.isEmpty()) {
            return;
        }
        if (caster == null) {
            return;
        }
        BattleEffectChainAccess session = gameUnitQueryService.getEffectChain(caster);
        if (session == null) {
            return;
        }
        session.addEffectsFromCfg(effectIds, caster, nextTargets, nowMillis, nextStartSkillUnit, sourceSkill, chainPos,
            chainDir);
    }

    protected void triggerNextEffectCfgs(List<NextEffectCfg> nextCfgs,
        List<GameUnit> nextTargets,
        long nowMillis,
        GameUnit nextStartSkillUnit) {

        if (nextCfgs == null || nextCfgs.isEmpty()) {
            return;
        }
        if (caster == null) {
            return;
        }

        BattleEffectChainAccess session = resolveEffectChain();
        if (session == null) {
            return;
        }
        session.addEffectsFromNextCfgs(nextCfgs, caster, nextTargets, nowMillis, nextStartSkillUnit, sourceSkill,
            chainPos, chainDir);

    }

    /**
     * 子类实现：开始时的逻辑
     */
    protected abstract void onBegin();

    /**
     * 子类实现：更新时的逻辑
     * @param currentTime 当前时间
     * @param tickSpan 时间间隔
     * @return true表示效果应该被移除
     */
    protected abstract boolean onUpdate(long currentTime, int tickSpan);

    /**
     * 子类实现：结束时的逻辑
     */
    protected abstract void onEnd();

    /**
     * 将本效果标记为强制停止（由被依赖者结束触发）。
     */
    public void forceStop() {
        if (this.forceStop) {
            return;
        }

        // 对齐 C++ ForceStop：被依赖者结束时，依赖者应立即结束自身（不等待下一帧）。
        this.forceStop = true;
        this.suppressEndNextEffects = true;
        // 对齐 C++：ForceStop 后 uniqueId 置 0，用于标记实例已失效。
        this.uniqueId = 0;

        // 若已处于 active，则立刻执行 end()（end() 会因 forceStop=true 自动跳过 endNext 链）。
        if (active) {
            end();
        }
    }

    public void addDependentEffect(SkillEffect dependent) {
        if (dependent != null) {
            dependentEffects.add(dependent);
        }
    }

    protected void stopDependentEffects() {
        if (dependentEffects.isEmpty()) {
            return;
        }
        for (SkillEffect e : new ArrayList<>(dependentEffects)) {
            // 对齐 C++ StopDependedEffect：只处理仍“存活”的依赖者（ForceStop 会把 uniqueId 置 0）。
            if (e != null && e.getUniqueId() != 0) {
                e.forceStop();
            }
        }

        dependentEffects.clear();
    }

    /** 对齐 C++ IsUsingSkill：是否属于 USING 阶段管控的效果。 */
    public boolean isUsingSkillEffect() {
        return false;
    }

    /** 对齐 C++ IsCanStopUsing：USING 阶段收到移动意图时是否允许取消。 */
    public boolean canStopUsing() {
        return true;
    }

    /** 对齐 C++ IfCanMove：USING 阶段是否允许继续移动。 */
    public boolean canMoveWhileUsing() {
        return true;
    }

    /** 对齐 C++ `CSSSkillEffect::CheckCooldown()`：effect 层决定是否在当前时刻触发技能冷却。 */
    public void checkAndApplyCooldown(long currentTimeMillis) {
        if (sourceSkill == null || config == null) {
            return;
        }
        if (!sourceSkill.isCooldownAllowed() || !config.isCooldownEnabled()) {
            return;
        }
        sourceSkill.applyCooldownAt(currentTimeMillis);
    }

    // Getter和Setter方法

    public EffectConfig getConfig() {
        return config;
    }

    public GameUnit getCaster() {
        return caster;
    }

    public List<GameUnit> getTargets() {
        return targets;
    }

    public long getStartTime() {
        return startTime;
    }

    /**
     * 调整 startTime（主要用于 EffectMgr 的延迟触发：真正 begin 时刻才应作为 startTime 起点）。
     *
     * <p>注意：仅应在效果尚未开始（active=false）时调整。
     */
    public void setStartTime(long startTime) {
        this.startTime = startTime;
        onStartTimeChanged(startTime);
    }

    /**
     * 子类可覆写：当 startTime 被调度器调整时，同步重置内部计时器（如 lastTriggerTime）。
     */
    protected void onStartTimeChanged(long newStartTime) {
        // 默认空实现，由子类按需覆写
    }

    public boolean isActive() {
        return active;
    }

    public long getUniqueId() {
        return uniqueId;
    }

    public void setUniqueId(long uniqueId) {
        this.uniqueId = uniqueId;
    }

    public boolean isForceStop() {
        return forceStop;
    }

    public Skill getSourceSkill() {
        return sourceSkill;
    }

    public void setSourceSkill(Skill sourceSkill) {
        this.sourceSkill = sourceSkill;
    }

    public GameUnit getStartSkillUnit() {
        return startSkillUnit;
    }

    public void setStartSkillUnit(GameUnit startSkillUnit) {
        this.startSkillUnit = startSkillUnit;
    }

    public Position getChainPos() {
        return chainPos;
    }

    public void setChainPos(Position chainPos) {
        if (chainPos == null) {
            this.chainPos = null;
            return;
        }
        this.chainPos = new Position(chainPos.getX(), chainPos.getY(), chainPos.getZ());
    }

    public Vector3 getChainDir() {
        return chainDir;
    }

    public void setChainDir(Vector3 chainDir) {
        if (chainDir == null) {
            this.chainDir = null;
            return;
        }
        this.chainDir = new Vector3(chainDir.getX(), chainDir.getY(), chainDir.getZ());
    }

    /**
     * MoveHolder 默认实现：非 MoveEffect 的效果忽略 ForceMove 停止回调。
     */
    @Override
    public void onForceMoveStopped(GameUnit unit, int effectId, boolean finished) {
        // 默认空实现，由子类按需覆写
    }
}
