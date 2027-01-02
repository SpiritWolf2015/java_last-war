package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.ReleaseWay;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;

/**
 * 技能基础类
 *
 * 对应C++ SSSkill，实现完整的技能状态机
 *
 * @author AI Assistant
 * @version 2.0.0
 * @since 2025-01-07
 */
public class Skill {

    private final BattleUnitAccessFallbackService accessFallback;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final HeroService heroService;

    private final GameObjectService gameObjectService;

    private final SkillStateService skillStateService;

    private static final Logger LOGGER = LoggerFactory.getLogger(Skill.class);

    // 核心配置
    private SkillConfig config;         // 技能配置

    private GameUnit caster;            // 施法者
    private final BattleEffectFactory effectFactory;

    private final UnitCapabilityProviderAccess capabilityProvider;

    private GameUnit target;            // 目标单位

    private List<GameUnit> targets;     // 目标列表（AOE技能）

    // 状态机
    private SkillState state;           // 当前状态

    private long stateStartTime;        // 状态开始时间

    private boolean running;            // 是否正在运行

    // 运行时数据
    private long lastCastTime;              // 最后一次起手时间（对齐 C++ tBeginMilsec）

    private long currentCastBeginTimeMillis; // 当前这次释放的起手时间（对齐 C++ tBeginMilsec）

    private long cooldownEndTimeMillis;     // 冷却结束时间（对齐 C++ DoCoolDown 的时间戳语义）

    private int currentLevel;               // 当前等级

    private boolean interrupted;            // 是否被中断

    private boolean cooldownAllowed;        // 当前技能运行时是否允许进入冷却（对齐 C++ bIfCanCooldown）

    private boolean resourceConsumedForCurrentCast; // 当前这次释放是否已完成资源扣费（对齐 C++ CostConsume）

    private long normalAttackReleaseDurationMillis; // 普攻当前前摇总时长（对齐 C++ m_normalAttackReleaseTime）

    // 效果管理（对齐 C++：效果生命周期由 battle 级 EffectMgr 统一驱动）
    private long lastIntervalTrigger;   // 最后间隔触发时间

    /** 对齐 C++ `un32UsingEffectsArr`：USING 阶段的效果实例集合（用于移动/取消判定）。 */
    private final List<SkillEffect> usingEffects = new ArrayList<>();

    // 位置信息（用于地面目标技能）

    private float targetX, targetY, targetZ;

    /** 目标解析器：由 UnitSkillManagerAccess 注入，用于 AOE/范围技能的单位扫描。 */
    private TargetResolver targetResolver;

    public void setTargetResolver(TargetResolver targetResolver) {
        this.targetResolver = targetResolver;
    }

    public float getTargetX() {
        return targetX;
    }

    public float getTargetY() {
        return targetY;
    }

    public float getTargetZ() {
        return targetZ;
    }

    /** 取得战斗能力域；standalone（未走装配期绑定）时回落到单位所属战斗上下文。 */
    private BattleCombatAccess combatAccess(GameUnit unit) {
        return accessFallback != null ? accessFallback.getCombatAccess(unit) : unit.getBattleSession();
    }

    /** 取得行为能力域；standalone（未走装配期绑定）时回落到单位所属战斗上下文。 */
    private BattleUnitBehaviorAccess behaviorAccess(GameUnit unit) {
        return accessFallback != null ? accessFallback.getBehaviorAccess(unit) : unit.getBattleSession();
    }

    /**
     * 构造函数
     */
    /**
     * 构造技能实例并显式指定本场单位能力域访问回退服务，供运行期工厂与单测夹具使用。
     *
     * @param config 技能配置
     * @param caster 施法者
     * @param accessFallback 本场单位能力域访问回退服务
     */
    public Skill(SkillConfig config, GameUnit caster, BattleUnitAccessFallbackService accessFallback) {
        this(config, caster, accessFallback.effectFactory(), accessFallback.capabilityProvider(),
            accessFallback, accessFallback.gameObjectService(), accessFallback.gameUnitWriteDao(),
            accessFallback.heroService(), accessFallback.skillStateService());
    }

    public Skill(SkillConfig config, GameUnit caster, BattleEffectFactory effectFactory,
        UnitCapabilityProviderAccess capabilityProvider, BattleUnitAccessFallbackService accessFallback,
        GameObjectService gameObjectService, GameUnitWriteDao gameUnitWriteDao,
        HeroService heroService, SkillStateService skillStateService) {
        if (config == null) {
            throw new IllegalArgumentException("SkillConfig cannot be null");
        }
        if (caster == null) {
            throw new IllegalArgumentException("Caster cannot be null");
        }

        this.config = config;
        this.caster = caster;
        this.effectFactory = effectFactory;
        this.capabilityProvider = capabilityProvider;
        this.accessFallback = accessFallback;
        this.gameObjectService = gameObjectService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.heroService = heroService;
        this.skillStateService = skillStateService;
        this.state = SkillState.FREE;
        this.running = false;
        this.interrupted = false;
        this.currentLevel = config.getSkillLevel();
        this.lastCastTime = 0;
        this.currentCastBeginTimeMillis = 0;
        this.cooldownEndTimeMillis = 0;
        this.stateStartTime = 0;
        this.cooldownAllowed = true;
        this.normalAttackReleaseDurationMillis = 0;

        this.lastIntervalTrigger = 0;

        this.targets = new ArrayList<>();

    }

    /**
     * 技能心跳处理 - 核心状态机逻辑
     */
    public void heartBeat(long currentTime, int tickSpan) {
        if (!running) {
            return;
        }

        // 检查是否被中断
        if (interrupted) {
            forceEnd();
            return;
        }

        // 对齐 C++ `CheckStatus + UseSkillHeartBeat(TryCancle)`：
        // running 期间若进入被动态/特殊状态（如 Reliving/Controlled/Disarm 等），尝试走取消矩阵。
        if (isBlockedByRuntimeStatus()) {
            tryCancelInternal();
            return;
        }

        // 对齐 C++ `HeartBeat`：读条/前摇阶段若目标失效或距离超出（含 1000 容差），应取消技能。
        if (isOutOfReleaseRangeInCastState()) {
            tryCancelInternal();
            return;
        }

        // 状态机处理

        if (state == SkillState.PREPARING) {
            handlePreparingState(currentTime);
        } else if (state == SkillState.RELEASING) {
            handleReleasingState(currentTime);
        } else if (state == SkillState.USING) {
            handleUsingState(currentTime);
        } else if (state == SkillState.LASTING) {
            handleLastingState(currentTime);
        }
        // FREE 或 END 状态不需要处理

    }

    /**
     * 开始释放技能
     */
    public boolean startCast(long currentTime, GameUnit target, float targetX, float targetY, float targetZ) {
        // 检查是否可以释放
        if (!canCast(currentTime)) {
            return false;
        }

        // 对齐 C++ `CheckStatus()`：被控/眩晕/沉默时的释放限制
        // - 眩晕/被控：任何技能都不可释放
        // - 沉默：非普攻技能不可释放
        if ((caster.getMovement() != null && caster.getMovement().underControl) || caster.isStunned()) {
            return false;
        }
        if (caster.isSilenced() && getSkillType() != SkillType.NORMAL_ATTACK) {
            return false;
        }
        if (caster.isBlinded() && getSkillType() == SkillType.NORMAL_ATTACK) {
            return false;
        }
        if (caster.isDisarmed() && getSkillType() == SkillType.NORMAL_ATTACK) {
            return false;
        }

        // 对齐 C++ `CheckAndSetTarget/CheckTargetTypeCamp/IfInReleaseSkillRange`：目标与距离校验
        SkillTargetCate targetCate = config.getEffectiveSkillTargetCate();
        ReleaseWay releaseWay = config.getReleaseWay();

        // 对齐 C++ `ESReleaseWay_NO_TARGET`：显式无目标技能强制清空 target。
        if (releaseWay == ReleaseWay.NO_TARGET) {
            target = null;
        }

        // 对齐 C++：自目标技能允许在无显式 target 时自动落到 self（NO_TARGET 除外）。
        if (target == null
            && releaseWay != ReleaseWay.NO_TARGET
            && targetCate == SkillTargetCate.SELF) {
            target = caster;
        }

        // 对齐 C++ `CheckAndSetTarget`：
        // - NEED_TARGET/NEED_TARGET_NO_TURN：无 target 直接失败
        // - AUTO/NO_TARGET：允许空目标
        // - LEGACY：沿用 Java 旧 requiresTarget 规则
        if (target == null) {
            if (releaseWay == ReleaseWay.NEED_TARGET
                || releaseWay == ReleaseWay.NEED_TARGET_NO_TURN) {
                return false;
            }
            if (releaseWay == ReleaseWay.LEGACY && config.isRequiresTarget()) {
                return false;
            }
        }

        // 对齐 C++ `CheckAndSetTarget` 中的特殊技能分支：
        // 若命中“怒气技能槽位（GasSkill1/2）”，要求 Hero 处于 fury run state。
        if (!passesSpecialSkillTargetRule()) {
            return false;
        }

        if (target != null) {

            if (target.isDead() || target.isReliving()) {
                return false;
            }
            if (!config.isTargetAllowed(caster, target)) {
                return false;
            }

            // 距离校验：默认用施法距离（castRange）做一次硬限制
            float castRange = config.getCastRange();

            if (castRange > 0) {
                Position cp = gameObjectService.getPosition(caster);
                Position tp = gameObjectService.getPosition(target);
                if (cp != null && tp != null) {
                    double dx = cp.getX() - tp.getX();
                    double dz = cp.getZ() - tp.getZ();
                    double dist2 = dx * dx + dz * dz;
                    if (dist2 > (double) castRange * (double) castRange) {
                        return false;
                    }
                }
            }
        } else {
            // 无目标技能（例如地面技能）：仅当提供了坐标且 castRange>0 时做距离限制
            float castRange = config.getCastRange();
            if (castRange > 0 && (targetX != 0 || targetY != 0 || targetZ != 0)) {
                Position cp = gameObjectService.getPosition(caster);
                if (cp != null) {
                    double dx = cp.getX() - targetX;
                    double dz = cp.getZ() - targetZ;
                    double dist2 = dx * dx + dz * dz;
                    if (dist2 > (double) castRange * (double) castRange) {
                        return false;
                    }
                }
            }
        }

        // 设置目标
        this.target = target;
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;

        // 清理之前的状态
        this.targets.clear();
        this.usingEffects.clear();
        this.interrupted = false;
        this.resourceConsumedForCurrentCast = false;
        this.normalAttackReleaseDurationMillis = 0;

        // 开始状态机

        this.running = true;
        this.lastCastTime = currentTime;
        this.currentCastBeginTimeMillis = currentTime;
        this.cooldownAllowed = true;

        // 对齐 C++ SSSkill.h:86-87 IfHasPreTime()：只要存在前摇或释放时长就先进入 PREPARING（读条），
        // 否则（既无前摇也无释放时长且配置标记瞬发）才直接进入 RELEASING。
        // 注意：不能用 isInstant() 直接跳过前摇——回城(1100001) 的 instant=1 但 prepare=5000ms，
        // 必须走读条流程，否则表现为“瞬间回城”。
        boolean hasPreTime = config.getPrepareDuration() > 0 || config.getReleaseDuration() > 0;
        if (!hasPreTime && config.isInstant()) {
            enterReleasing(currentTime);
        } else {
            enterPreparing(currentTime);
        }

        // 对于 0ms 的准备/前摇/后摇阶段：同帧推进状态机，避免要求额外 heartBeat 才能触发 effect。

        advanceImmediateStateTransitions(currentTime);

        LOGGER.debug("Skill {} started casting: target={}, pos=({}, {}, {})",
            config.getSkillName(), target != null ? target.getObjectId() : "none",
            targetX, targetY, targetZ);

        return true;
    }

    /**
     * 对齐 C++ `CSSHero::IsGasSkill + CheckUseGasSkill`：
     * 特殊技能（怒气槽位技能）需要 Hero 处于 fury run state。
     */
    private boolean passesSpecialSkillTargetRule() {
        if (!(caster instanceof Hero hero)) {
            return true;
        }

        int skillId = getSkillId();
        if (skillId <= 0) {
            return true;
        }

        if (!isHeroGasSkill(hero, skillId)) {
            return true;
        }

        return heroService.isFuryRunState(hero);
    }

    private boolean isHeroGasSkill(Hero hero, int skillId) {
        BattleConfigLookup config = hero.getBattleSession();
        if (config == null) {
            return false;
        }
        int[] heroSkills = config.getUnitConfig().getHeroSkillList(hero.getHeroTypeId());
        if (heroSkills == null || heroSkills.length <= 3) {
            return false;
        }

        return (heroSkills[2] > 0 && heroSkills[2] == skillId)
            || (heroSkills[3] > 0 && heroSkills[3] == skillId);
    }

    /**
     * 中断技能
     */
    public void interrupt() {
        if (running && config.isInterruptible() && skillStateService.canBeInterrupted(state)) {
            this.interrupted = true;
            LOGGER.debug("Skill {} was interrupted", config.getSkillName());
        }
    }

    /**
     * 对齐 C++ `IfMasterMoveAble`：当前技能是否允许施法者移动。
     */
    public boolean canMoveWhileRunning() {
        if (!running) {
            return true;
        }
        if (state != SkillState.USING) {
            return true;
        }
        for (SkillEffect e : usingEffects) {
            if (e == null || !e.isActive() || e.isForceStop()) {
                continue;
            }
            if (!e.canMoveWhileUsing()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 对齐 C++ `TryCancle`（移动触发路径的最小实现）。
     *
     * @return true=本次移动请求允许继续；false=拒绝移动
     */
    public boolean tryCancelForMove() {
        return tryCancelInternal();
    }

    /**
     * 对齐 C++ `TryCancle`：按状态与 USING 效果矩阵决定是否可取消。
     */
    private boolean tryCancelInternal() {
        if (!running) {
            return true;
        }

        boolean canCancel;
        if (state == SkillState.PREPARING || state == SkillState.RELEASING || state == SkillState.LASTING) {
            canCancel = true;
        } else if (state == SkillState.USING) {
            canCancel = true;
            for (SkillEffect e : usingEffects) {
                if (e == null || !e.isActive() || e.isForceStop()) {
                    continue;
                }
                if (!e.canStopUsing()) {
                    canCancel = false;
                    break;
                }
            }
        } else {
            canCancel = false;
        }

        if (!canCancel) {
            return false;
        }

        if (state == SkillState.USING) {
            for (SkillEffect e : usingEffects) {
                if (e == null || !e.isActive() || e.isForceStop()) {
                    continue;
                }
                e.forceStop();
            }
        }

        forceEnd();
        return true;
    }

    /**
     * 对齐 C++ `CheckStatus` 在 running 期间的约束。
     */
    private boolean isBlockedByRuntimeStatus() {
        if (caster == null) {
            return true;
        }

        // 被动态（Reliving/Dead/Controlled）
        if (caster.isDead() || caster.isReliving()
            || (caster.getMovement() != null && caster.getMovement().underControl)
            || caster.isStunned()) {
            return true;
        }

        // 沉默：非普攻不可持续。
        // 当前只认 `isSilenced()` 为活跃沉默链；历史 silent 兼容位已物理删除。

        if (caster.isSilenced() && getSkillType() != SkillType.NORMAL_ATTACK) {

            return true;
        }

        // 致盲/缴械：普攻不可持续
        if ((caster.isBlinded() || caster.isDisarmed()) && getSkillType() == SkillType.NORMAL_ATTACK) {
            return true;
        }

        return false;
    }

    /**
     * 对齐 C++ `HeartBeat`：在 PREPARING/RELEASING 阶段持续检查目标有效性与施法距离。
     */
    private boolean isOutOfReleaseRangeInCastState() {
        if (state != SkillState.PREPARING && state != SkillState.RELEASING) {
            return false;
        }
        if (caster == null || config == null || target == null) {
            return false;
        }

        if (target.isDead() || target.isReliving()) {
            return true;
        }

        float castRange = config.getCastRange();
        if (castRange <= 0) {
            return false;
        }

        Position cp = gameObjectService.getPosition(caster);
        Position tp = gameObjectService.getPosition(target);
        if (cp == null || tp == null) {
            return false;
        }

        double dx = cp.getX() - tp.getX();
        double dz = cp.getZ() - tp.getZ();
        double dist2 = dx * dx + dz * dz;

        double allowed = Math.max(0.0, castRange + SkillConsts.RELEASE_RANGE_HEARTBEAT_BUFFER);
        return dist2 > allowed * allowed;
    }

    /**
     * 强制结束技能
     */
    public void forceEnd() {
        if (running) {
            // 注意：对齐 C++：Skill 结束/被中断不等于“所有已创建效果都被清理”。
            // 效果生命周期由 battle 级 EffectMgr 统一调度。

            // 重置状态
            this.running = false;
            this.state = SkillState.END;
            this.interrupted = false;
            this.resourceConsumedForCurrentCast = false;
            this.normalAttackReleaseDurationMillis = 0;
            this.usingEffects.clear();

            if (caster != null) {
                behaviorAccess(caster).clearSkillSyncState(caster);
            }

            LOGGER.debug("Skill {} force ended", config.getSkillName());
        }
    }

    private void advanceImmediateStateTransitions(long currentTime) {
        boolean progressed = true;
        while (progressed && running) {
            progressed = false;
            if (state == SkillState.PREPARING && config.getPrepareDuration() <= 0) {
                enterReleasing(currentTime);
                progressed = true;
                continue;
            }
            if (state == SkillState.RELEASING && config.getReleaseDuration() <= 0) {
                completeReleasing(currentTime);
                progressed = true;
                continue;
            }
            if (state == SkillState.USING && !hasActiveUsingEffects()) {
                if (shouldUseConfiguredUsingDurationFallback() && config.getUsingDuration() > 0) {
                    break;
                }
                finishUsingState(currentTime);
                progressed = true;
                continue;
            }
            if (state == SkillState.LASTING && config.getLastingDuration() <= 0) {
                end();
                progressed = true;
            }
        }
    }

    void registerUsingEffect(SkillEffect effect) {
        if (effect == null || !running || effect.isForceStop() || !effect.isActive() || !effect.isUsingSkillEffect()) {
            return;
        }
        if (!usingEffects.contains(effect)) {
            usingEffects.add(effect);
        }
    }

    void unregisterUsingEffect(SkillEffect effect) {
        if (effect == null) {
            return;
        }
        usingEffects.remove(effect);
    }

    private boolean hasActiveUsingEffects() {
        pruneUsingEffects();
        return !usingEffects.isEmpty();
    }

    private void pruneUsingEffects() {
        var iterator = usingEffects.iterator();
        while (iterator.hasNext()) {
            var effect = iterator.next();
            if (effect == null || !effect.isActive() || effect.isForceStop()
                || !effect.isUsingSkillEffect()) {
                iterator.remove();
            }
        }
    }

    private boolean shouldUseConfiguredUsingDurationFallback() {
        return config != null && config.getUsingDuration() > 0 && !hasPrimaryUsingEffectSignalConfig();
    }

    /**
     * 主 effect 中若存在能显式托住 USING 生命周期的配置，则优先交给 effect begin/end 驱动退出。
     * 当前 Java 对齐 C++ 的 using-signal 来源主要是 LeadingEffect；
     * 仅 intervalEffects/普通结算 effect 的技能，仍保留 usingDuration 兜底。
     */
    private boolean hasPrimaryUsingEffectSignalConfig() {
        if (config == null || config.getEffects() == null || config.getEffects().isEmpty()) {
            return false;
        }
        for (EffectConfig effectConfig : config.getEffects()) {
            if (effectConfig == null) {
                continue;
            }
            if (effectConfig.getEffectType() == EffectType.LEADING) {
                return true;
            }
        }
        return false;
    }

    private void completeReleasing(long currentTime) {
        normalAttackReleaseDurationMillis = 0;
        if (!consumeResourcesForCurrentCast()) {
            forceEnd();
            return;
        }
        if (!hasRuntimeEffectConfigs()) {
            applyCooldownAt(currentTime);
        }
        createSkillEffects(currentTime);
        if (hasActiveUsingEffects() || shouldUseConfiguredUsingDurationFallback()) {
            enterUsing(currentTime);
        } else if (config.getLastingDuration() > 0) {
            enterLasting(currentTime);
        } else {
            end();
        }
    }

    private void finishUsingState(long currentTime) {
        if (config.getLastingDuration() > 0) {
            enterLasting(currentTime);
        } else {
            end();
        }
    }

    // ==================== 状态机处理方法 ====================

    /**
     * 进入准备阶段
     */
    private void enterPreparing(long currentTime) {
        this.state = SkillState.PREPARING;
        this.stateStartTime = currentTime;

        // 对齐 C++ SyncState：进入技能准备态时需要下发 PrepareSkillState。
        if (caster != null) {
            long tarGuid = (target != null) ? target.getObjectId() : 0L;
            gameUnitWriteDao.setSkillSyncState(caster, SkillState.PREPARING, getSkillId(), tarGuid);
        }

        // 触发准备阶段事件
        onEnterPreparing();
    }

    /**
     * 处理准备阶段
     */
    private void handlePreparingState(long currentTime) {
        long elapsed = currentTime - stateStartTime;

        if (elapsed >= config.getPrepareDuration()) {
            enterReleasing(currentTime);
        }
    }

    /**
     * 进入释放阶段
     */
    private void enterReleasing(long currentTime) {
        this.state = SkillState.RELEASING;
        this.stateStartTime = currentTime;
        this.normalAttackReleaseDurationMillis = resolveCurrentReleaseDurationMillis();

        // 对齐 C++ SyncState：进入释放态时下发 ReleasingSkillState。
        if (caster != null) {
            long tarGuid = (target != null) ? target.getObjectId() : 0L;
            gameUnitWriteDao.setSkillSyncState(caster, SkillState.RELEASING, getSkillId(), tarGuid);
        }

        // 触发释放阶段事件
        onEnterReleasing();
    }

    /**
     * 处理释放阶段
     */
    private void handleReleasingState(long currentTime) {
        long elapsed = currentTime - stateStartTime;

        if (elapsed >= resolveCurrentReleaseDurationMillis()) {
            completeReleasing(currentTime);
        }
    }

    /**
     * 进入使用阶段
     */
    private void enterUsing(long currentTime) {
        this.state = SkillState.USING;
        this.stateStartTime = currentTime;

        // 对齐 C++ SyncState：进入使用态时下发 UsingSkillState。
        if (caster != null) {
            long tarGuid = (target != null) ? target.getObjectId() : 0L;
            gameUnitWriteDao.setSkillSyncState(caster, SkillState.USING, getSkillId(), tarGuid);
        }

        // 引导技能：USING 阶段也允许按 intervalTime 触发 intervalEffects。
        this.lastIntervalTrigger = currentTime;

        // 触发使用阶段事件
        onEnterUsing();
    }

    /**
     * 处理使用阶段
     */
    private void handleUsingState(long currentTime) {
        long elapsed = currentTime - stateStartTime;

        // Leading/引导：USING 阶段周期触发 intervalEffects
        if (config.isChanneling() && config.getIntervalTime() > 0 &&
            currentTime - lastIntervalTrigger >= config.getIntervalTime()) {

            triggerIntervalEffects(currentTime);
            lastIntervalTrigger = currentTime;
        }

        if (hasActiveUsingEffects()) {
            return;
        }

        if (shouldUseConfiguredUsingDurationFallback() && elapsed < config.getUsingDuration()) {
            return;
        }

        finishUsingState(currentTime);
    }

    /**
     * 进入持续阶段
     */
    private void enterLasting(long currentTime) {
        this.state = SkillState.LASTING;
        this.stateStartTime = currentTime;
        this.lastIntervalTrigger = currentTime;

        // 对齐 C++ SyncState：进入持续态时下发 LastingSkillState。
        if (caster != null) {
            long tarGuid = (target != null) ? target.getObjectId() : 0L;
            gameUnitWriteDao.setSkillSyncState(caster, SkillState.LASTING, getSkillId(), tarGuid);
        }

        // 触发持续阶段事件
        onEnterLasting();
    }

    /**
     * 处理持续阶段
     */
    private void handleLastingState(long currentTime) {
        long elapsed = currentTime - stateStartTime;

        // 检查间隔效果触发
        if (config.getIntervalTime() > 0 &&
            currentTime - lastIntervalTrigger >= config.getIntervalTime()) {

            triggerIntervalEffects(currentTime);
            lastIntervalTrigger = currentTime;
        }

        // 检查持续时间
        if (elapsed >= config.getLastingDuration()) {
            end();
        }
    }

    /**
     * 结束技能
     */
    private void end() {
        this.running = false;
        this.state = SkillState.END;
        this.resourceConsumedForCurrentCast = false;
        this.normalAttackReleaseDurationMillis = 0;
        this.usingEffects.clear();

        if (caster != null) {

            behaviorAccess(caster).clearSkillSyncState(caster);
        }

        // 触发结束事件
        onEnd();

        LOGGER.debug("Skill {} ended normally", config.getSkillName());
    }

    // ==================== 效果处理方法 ====================

    /**
     * 创建技能效果
     */
    private void createSkillEffects(long currentTime) {
        // 确定目标列表
        resolveTargets();
        // 定位「技能起手但没效果」的埋点：效果链相关类原本没有任何日志，
        // 联调时靠这两条判断是配置里就没有效果、还是有效果但没建出来
        LOGGER.info("[SKILL_EFFECT] create: skillId={} caster={} targetCount={} effectIds={} battleId={} "
                + "normalAttack={} target={} effectTypes={}",
            config != null ? config.getSkillId() : -1,
            caster != null ? caster.getObjectId() : 0L,
            targets != null ? targets.size() : -1,
            config != null && config.getEffects() != null ? config.getEffects().size() : -1,
            config != null && config.getEffects() != null ? joinEffectIds() : "null",
            caster != null && caster.getBattleSession() != null
                ? caster.getBattleSession().getBattleId() : -1L,
            getSkillType() == SkillType.NORMAL_ATTACK,
            targets != null && !targets.isEmpty() ? targets.get(0).getObjectId() : 0L,
            describeEffectTypes());
        BattleUnitSpaceLookup space = caster != null ? caster.getBattleSession() : null;
        BattleEffectChainAccess effectChain = caster != null ? caster.getBattleSession() : null;
        // 对齐 C++：召唤物/士兵释放技能时，效果归属与被动触发应重映射到父英雄。

        GameUnit masterForEffects = caster;
        if (space != null && caster != null) {
            GameUnit remap = space.resolveMasterAsHeroForEffects(caster);
            if (remap != null) {
                masterForEffects = remap;
            }
        }

        List<SkillEffect> createdThisCast = new ArrayList<>();

        // 对齐 C++：释放技能前触发被动（Attack/UseSkill）
        if (effectChain != null && masterForEffects != null) {
            com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager pm =
                effectChain.getPassiveSkillManager();
            if (pm != null) {
                com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType triggerType =
                    (getSkillType() == SkillType.NORMAL_ATTACK)
                        ? com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType.ATTACK
                        : com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType.USE_SKILL;

                pm.trigger(masterForEffects, triggerType, target, 0, 0, 0, currentTime);
            }
        }

        // 为每个效果配置创建效果实例（先创建，再统一做依赖挂接，最后交给 EffectMgr 调度）。
        for (EffectConfig effectConfig : config.getEffects()) {
            SkillEffect effect = effectFactory.createEffect(effectConfig, masterForEffects, targets, currentTime);
            if (effect == null) {
                continue;
            }

            // 绑定“源技能上下文”（对齐 C++：被动触发链需要知道普攻/技能等语义）
            effect.setSourceSkill(this);
            createdThisCast.add(effect);

        }

        // 依赖效果：对齐 C++ AddEffectsFromCfg：
        // - 依赖挂接按“配置顺序”生效（依赖者必须出现在被依赖者之后）
        // - 只认“最近一个被依赖者”（后续声明会覆盖此前 owner）
        if (!createdThisCast.isEmpty()) {
            SkillEffect dependedOwner = null;
            java.util.List<Integer> dependedArr = null;

            for (SkillEffect e : createdThisCast) {
                if (e == null || e.getConfig() == null) {
                    continue;
                }
                int effectId = e.getConfig().getEffectId();
                if (effectId <= 0) {
                    continue;
                }

                if (dependedOwner != null && dependedArr != null && !dependedArr.isEmpty()
                    && dependedArr.contains(effectId)) {
                    dependedOwner.addDependentEffect(e);
                }

                java.util.List<Integer> selfDependedArr = e.getConfig().getDependentEffectIds();
                if (selfDependedArr != null && !selfDependedArr.isEmpty()) {
                    dependedOwner = e;
                    dependedArr = selfDependedArr;
                }
            }
        }

        // 交由 battle 级 EffectMgr 统一调度（技能结束后效果仍可继续）。
        for (SkillEffect effect : createdThisCast) {
            if (effect == null) {
                continue;
            }
            if (effectChain != null) {
                effectChain.addEffect(effect, currentTime);
            } else {
                // fallback：没有 battle（极少数单元测试/离线环境），直接 begin 让效果自行运行
                effect.begin();
            }
        }
    }

    /**
     * 触发间隔效果
     */
    private void triggerIntervalEffects(long currentTime) {
        BattleUnitSpaceLookup space = caster != null ? caster.getBattleSession() : null;
        BattleEffectChainAccess effectChain = caster != null ? caster.getBattleSession() : null;
        GameUnit masterForEffects = caster;
        if (space != null && caster != null) {
            GameUnit remap = space.resolveMasterAsHeroForEffects(caster);
            if (remap != null) {
                masterForEffects = remap;
            }
        }

        for (EffectConfig effectConfig : config.getIntervalEffects()) {
            SkillEffect effect = effectFactory.createEffect(effectConfig, masterForEffects, targets, currentTime);
            if (effect == null) {
                continue;
            }

            // 绑定“源技能上下文”（对齐 C++：被动触发链需要知道普攻/技能等语义）
            effect.setSourceSkill(this);

            // 间隔效果也可能带 delay/持续时间；交由 battle 级 EffectMgr 统一驱动其生命周期。
            if (effectChain != null) {
                effectChain.addEffect(effect, currentTime);
            } else {
                effect.begin();
            }
        }
    }

    /**
     * 解析目标列表
     */
    private void resolveTargets() {
        targets.clear();

        if (target != null && !target.isDead()) {
            targets.add(target);
        }

        if (config == null) {
            return;
        }

        if (targets.isEmpty()
            && caster != null
            && config.getEffectiveSkillTargetCate() == SkillTargetCate.SELF) {
            targets.add(caster);
        }

        // Range：允许 effectConfig 自带 maxTargets 触发 AOE，不强依赖 SkillConfig.isAOE()
        int extraMaxTargets = 1;
        for (EffectConfig ec : config.getEffects()) {
            if (ec == null) {
                continue;
            }
            extraMaxTargets = Math.max(extraMaxTargets, Math.max(1, ec.getMaxTargets()));
        }
        for (EffectConfig ec : config.getIntervalEffects()) {
            if (ec == null) {
                continue;
            }
            extraMaxTargets = Math.max(extraMaxTargets, Math.max(1, ec.getMaxTargets()));
        }
        int maxTargets = Math.max(1, Math.max(config.getMaxTargets(), extraMaxTargets));

        // AOE/范围：从 resolver 里拿候选集（battle 内扫描），再按 maxTargets 截断
        if (maxTargets > 1 && targetResolver != null) {
            List<GameUnit> resolved;
            try {
                resolved = targetResolver.resolve(this);
            } catch (Exception e) {
                LOGGER.warn("resolveTargets failed for skillId={}", getSkillId(), e);
                return;
            }

            if (resolved == null || resolved.isEmpty()) {
                return;
            }

            for (GameUnit u : resolved) {
                if (targets.size() >= maxTargets) {
                    break;
                }
                if (u == null || u.isDead()) {
                    continue;
                }

                boolean exists = false;
                long uid = u.getObjectId();
                for (GameUnit existing : targets) {
                    if (existing != null && existing.getObjectId() == uid) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    targets.add(u);
                }
            }
        }
    }

    // ==================== 事件回调方法 ====================

    /**
     * 进入准备阶段时触发
     */
    protected void onEnterPreparing() {
        // 子类可以重写此方法
    }

    /**
     * 进入释放阶段时触发
     */
    protected void onEnterReleasing() {
        // 子类可以重写此方法
    }

    /**
     * 进入使用阶段时触发
     */
    protected void onEnterUsing() {
        // 子类可以重写此方法
    }

    /**
     * 进入持续阶段时触发
     */
    protected void onEnterLasting() {
        // 子类可以重写此方法
    }

    /**
     * 技能结束时触发
     */
    protected void onEnd() {
        // 子类可以重写此方法
    }

    // ==================== 公共方法 ====================

    /**
     * 检查技能是否可以释放
     */
    public boolean canCast(long currentTime) {
        // 检查技能是否可用
        if (config == null || caster == null) {
            return false;
        }

        // 检查施法者状态
        if (caster.isDead() || caster.isReliving()) {
            return false;
        }

        // 检查是否正在运行
        if (running) {
            return false;
        }

        // 对齐 C++ `CheckStatus()`：被控/眩晕/沉默/缴械时的释放限制
        // - 眩晕/被控：任何技能都不可释放
        // - 沉默：非普攻技能不可释放（当前只认 `isSilenced()` 主链）
        // - 缴械：普攻不可释放
        if ((caster.getMovement() != null && caster.getMovement().underControl) || caster.isStunned()) {
            return false;
        }
        if (caster.isSilenced() && getSkillType() != SkillType.NORMAL_ATTACK) {
            return false;
        }

        if (caster.isBlinded() && getSkillType() == SkillType.NORMAL_ATTACK) {
            return false;
        }
        if (caster.isDisarmed() && getSkillType() == SkillType.NORMAL_ATTACK) {
            return false;
        }

        // 检查冷却
        if (isInCooldown(currentTime)) {
            return false;
        }

        // 检查法力消耗
        if (caster.getCurrentMana() < config.getManaCost()) {
            return false;
        }

        // 检查生命消耗（对齐 C++ `CheckConsume()`：仅在当前 HP < cost 时失败，允许等于 cost）
        if (caster.getCurrentHealth() < config.getHealthCost()) {
            return false;
        }

        // 对齐 C++ 主动技能 ConsumeCP：仅英雄检查个人 CP 起手门禁。
                if (caster.getObjectType() == GameObjectType.HERO && caster.getPersonalCp() < Math.max(0,
            config.getConsumeCp())) {
            return false;
        }

        return true;
    }

    /**
     * 对齐 C++ `CheckCooldown -> DoCoolDown()`：
     * - `currentTimeMillis` 对应 C++ `tStateMilsec/now`
     * - `currentCastBeginTimeMillis` 对应 C++ `tBeginMilsec`
     * - 允许把冷却触发点后移到 effect Begin/失败路径，而不是固定写死在 `startCast(...)`
     */
    public void applyCooldownAt(long currentTimeMillis) {
        if (config == null || !cooldownAllowed) {
            return;
        }

        int cd = Math.max(0, config.getCooldownTime());
        int releaseMs = Math.max(0, config.getReleaseDuration());

        if (getSkillType() == SkillType.NORMAL_ATTACK) {
            int raw = (caster != null) ? caster.getAttackSpeed() : 1000;
            int atkSpeedPermille = normalizeAttackSpeedPermille(raw);
            long scaledRelease = (long) releaseMs * (long) atkSpeedPermille / 1000L;
            long standCooldown = (long) (cd + releaseMs) * (long) atkSpeedPermille / 1000L;

            long prevCdEnd = cooldownEndTimeMillis;
            if (prevCdEnd > 0 && (prevCdEnd + scaledRelease + 150L) > currentTimeMillis) {
                cooldownEndTimeMillis = prevCdEnd + standCooldown;
            } else {
                long beginTime = currentCastBeginTimeMillis > 0 ? currentCastBeginTimeMillis : currentTimeMillis;
                cooldownEndTimeMillis = beginTime + standCooldown;
            }
        } else if (cd <= 0) {
            cooldownEndTimeMillis = 0;
        } else {
            int reducePermille = 0;
            if (caster != null) {
                reducePermille = caster.getCooldownReducePermille();
            }
            if (reducePermille < 0) {
                reducePermille = 0;
            } else if (reducePermille > 1000) {
                reducePermille = 1000;
            }

            long scaledCd = (long) (cd * (1.0 - reducePermille / 1000.0));
            if (scaledCd < 0) {
                scaledCd = 0;
            }
            cooldownEndTimeMillis = currentTimeMillis + scaledCd;
        }

        if (cooldownEndTimeMillis < 0) {
            cooldownEndTimeMillis = 0;
        }

        if (caster instanceof Hero hero) {
            BattleNotifyGateway notify = hero.getBattleSession();
            if (notify != null) {
                notify.notifySkillInfoChanged(hero.getObjectId());
            }
        }
    }

    /**
     * 兼容：把 Java 历史的“百分比攻速（100=基准）”统一成“千分比攻速（1000=基准）”。
     */
    private int normalizeAttackSpeedPermille(int raw) {
        if (raw <= 0) {
            return 1000;
        }
        // 约定：0..300 视为百分比（100 => 1000），更大的值视为已是千分比。
        if (raw <= 300) {
            return raw * 10;
        }
        return raw;
    }

    private long resolveCurrentReleaseDurationMillis() {
        if (getSkillType() != SkillType.NORMAL_ATTACK) {
            return Math.max(0L, config != null ? config.getReleaseDuration() : 0L);
        }
        if (normalAttackReleaseDurationMillis > 0L) {
            return normalAttackReleaseDurationMillis;
        }
        if (config == null) {
            return 0L;
        }
        int releaseMs = Math.max(0, config.getReleaseDuration());
        int attackSpeed = normalizeAttackSpeedPermille(caster != null ? caster.getAttackSpeed() : 1000);
        return scaleByAttackSpeed(releaseMs, attackSpeed);
    }

    private long scaleByAttackSpeed(long baseDurationMillis, int attackSpeedPermille) {
        if (baseDurationMillis <= 0L) {
            return 0L;
        }
        int normalized = attackSpeedPermille > 0 ? attackSpeedPermille : 1000;
        return Math.max(0L, baseDurationMillis * normalized / 1000L);
    }

    private long rescaleRemainingDuration(long durationMillis, int oldAttackSpeed, int newAttackSpeed) {
        if (durationMillis <= 0L) {
            return 0L;
        }
        int oldPermille = normalizeAttackSpeedPermille(oldAttackSpeed);
        int newPermille = normalizeAttackSpeedPermille(newAttackSpeed);
        if (oldPermille <= 0 || newPermille <= 0 || oldPermille == newPermille) {
            return Math.max(0L, durationMillis);
        }
        return Math.max(0L, durationMillis * newPermille / oldPermille);
    }

    /**
     * 对齐 C++ `CSSSkill::OnValueChanged(...)`：仅普攻在 release/cooldown 中需要按攻速变化回写剩余时间。
     */
    public void onCasterAttackSpeedChanged(int oldAttackSpeed, int newAttackSpeed, long currentTime) {
        if (getSkillType() != SkillType.NORMAL_ATTACK || oldAttackSpeed <= 0 || newAttackSpeed <= 0) {
            return;
        }
        if (normalizeAttackSpeedPermille(oldAttackSpeed) == normalizeAttackSpeedPermille(newAttackSpeed)) {
            return;
        }

        if (state == SkillState.RELEASING && normalAttackReleaseDurationMillis > 0L) {
            long elapsed = Math.max(0L, currentTime - stateStartTime);
            long remainingOld = normalAttackReleaseDurationMillis - elapsed;
            if (remainingOld > 0L) {
                long totalNew =
                    rescaleRemainingDuration(normalAttackReleaseDurationMillis, oldAttackSpeed, newAttackSpeed);
                long remainingNew = rescaleRemainingDuration(remainingOld, oldAttackSpeed, newAttackSpeed);
                normalAttackReleaseDurationMillis += (remainingNew - remainingOld);
                currentCastBeginTimeMillis += (totalNew - normalAttackReleaseDurationMillis);
            }
            return;
        }

        if (cooldownEndTimeMillis > currentTime) {
            long remainingOld = cooldownEndTimeMillis - currentTime;
            long remainingNew = rescaleRemainingDuration(remainingOld, oldAttackSpeed, newAttackSpeed);
            cooldownEndTimeMillis += (remainingNew - remainingOld);
            notifySkillInfoChangedIfHero();
        }
    }

    private void notifySkillInfoChangedIfHero() {
        if (!(caster instanceof Hero hero)) {
            return;
        }
        BattleNotifyGateway notify = hero.getBattleSession();
        if (notify != null) {
            notify.notifySkillInfoChanged(hero.getObjectId());
        }
    }

    private boolean hasRuntimeEffectConfigs() {

        return (config.getEffects() != null && !config.getEffects().isEmpty())
            || (config.getIntervalEffects() != null && !config.getIntervalEffects().isEmpty());
    }

    private boolean consumeResourcesForCurrentCast() {
        if (resourceConsumedForCurrentCast) {
            return true;
        }
        if (caster == null || config == null) {
            return false;
        }

        int manaCost = Math.max(0, config.getManaCost());
        int healthCost = Math.max(0, config.getHealthCost());
        int consumeCp = Math.max(0, config.getConsumeCp());
        if (caster.getCurrentMana() < manaCost) {
            return false;
        }
        if (caster.getCurrentHealth() < healthCost) {
            return false;
        }
        if (caster.getObjectType() == GameObjectType.HERO && caster.getPersonalCp() < consumeCp) {
            return false;
        }

        if (manaCost > 0) {
            combatAccess(caster).restoreMana(caster, -manaCost);
        }
        if (healthCost > 0) {
            if (!combatAccess(caster).consumeHealth(caster, healthCost,
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume)) {
                return false;
            }
        }
        if (caster.getObjectType() == GameObjectType.HERO && consumeCp > 0) {
            if (!combatAccess(caster).changePersonalCp(caster, -consumeCp)) {
                return false;
            }
            BattleOutboundGateway outbound = capabilityProvider.getOutbound(caster);
            if (outbound != null) {
                outbound.notifyCurCp(caster.getObjectId(), caster.getPersonalCp(), caster.getTeamCp());
            }
        }

        resourceConsumedForCurrentCast = true;
        return true;

    }

    public boolean isCooldownAllowed() {

        return cooldownAllowed;
    }

    public void setCooldownAllowed(boolean cooldownAllowed) {
        this.cooldownAllowed = cooldownAllowed;
    }

    /**
     * 获取剩余冷却时间
     */
    public long getRemainingCooldown(long currentTime) {
        if (cooldownEndTimeMillis <= 0) {
            return 0;
        }
        long remain = cooldownEndTimeMillis - currentTime;
        return Math.max(0, remain);
    }

    /**
     * 是否在冷却中
     */
    public boolean isInCooldown(long currentTime) {
        return getRemainingCooldown(currentTime) > 0;
    }

    /**
     * 重置冷却
     */
    public void resetCooldown() {
        this.lastCastTime = 0;
        this.currentCastBeginTimeMillis = 0;
        this.cooldownEndTimeMillis = 0;
        this.cooldownAllowed = true;
        this.resourceConsumedForCurrentCast = false;
        this.normalAttackReleaseDurationMillis = 0;

        LOGGER.debug("Skill {} cooldown reset", config.getSkillName());

    }

    /**
     * 升级技能
     */
    public void upgrade() {
        currentLevel++;
        LOGGER.info("Skill {} upgraded to level {}", config.getSkillName(), currentLevel);
    }

    /**
     * 升级技能（带升级数量）
     */
    public void upgradeSkill(int levelUp) {
        for (int i = 0; i < levelUp; i++) {
            upgrade();
        }
    }

    /**
     * 更新技能冷却
     */
    public void updateCooldown(long currentTime) {
        this.lastCastTime = currentTime;
        this.currentCastBeginTimeMillis = currentTime;
        this.cooldownAllowed = true;
        applyCooldownAt(currentTime);
    }

    /**
     * 获取技能信息字符串
     */
    public String getInfoString() {
        return String.format("技能{id=%d, 名称=%s, 等级=%d, 状态=%s, 冷却=%dms, 法力消耗=%d}",
            config.getSkillId(), config.getSkillName(), currentLevel, state.getName(),
            config.getCooldownTime(), config.getManaCost());
    }

    @Override
    public String toString() {
        return getInfoString();
    }

    // ==================== Getter和Setter方法 ====================

    public SkillConfig getConfig() {
        return config;
    }

    public GameUnit getCaster() {
        return caster;
    }

    public GameUnit getTarget() {
        return target;
    }

    public List<GameUnit> getTargets() {
        return new ArrayList<>(targets);
    }

    /**
     * 把本次技能的效果类型拼成字符串，供诊断「客户端有没有特效」时用：
     * 表现类效果（Emit / Range / Leading）是否出现在配置里，一眼可辨。
     *
     * @return 效果类型列表；无配置时返回 none
     */
    private String describeEffectTypes() {
        if (config == null || config.getEffects() == null || config.getEffects().isEmpty()) {
            return "none";
        }
        StringBuilder sb = new StringBuilder();
        for (var e : config.getEffects()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(e == null ? "null" : String.valueOf(e.getEffectType()));
        }
        return sb.toString();
    }

    public SkillState getState() {
        return state;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isInterrupted() {
        return interrupted;
    }

    public int getCurrentLevel() {
        return currentLevel;
    }

    public void setCurrentLevel(int currentLevel) {
        this.currentLevel = currentLevel;
    }

    public long getLastCastTime() {
        return lastCastTime;
    }

    public long getStateStartTime() {
        return stateStartTime;
    }

    // 兼容性方法（保持与旧版本的兼容）
    public int getSkillId() {
        return config != null ? config.getSkillId() : 0;
    }

    public String getSkillName() {
        return config != null ? config.getSkillName() : "";
    }

    public String getName() {
        return getSkillName();
    }

    public int getSkillLevel() {
        return currentLevel;
    }

    public SkillType getSkillType() {
        return config != null ? config.getSkillType() : SkillType.UNKNOWN;
    }

    public int getManaCost() {
        return config != null ? config.getManaCost() : 0;
    }

    public long getCooldownTime() {
        return config != null ? config.getCooldownTime() : 0;
    }

    public float getCastRange() {
        return config != null ? config.getCastRange() : 0;
    }

    public boolean isAvailable() {
        return config != null && !running;
    }

    public boolean canCast(long currentTime, int currentMana) {
        return canCast(currentTime) && currentMana >= getManaCost();
    }

    public void cast(long currentTime) {
        startCast(currentTime, null, 0, 0, 0);
    }

    /** 拼接配置效果 ID 列表，用于技能创建日志。 */
    private String joinEffectIds() {
        StringBuilder sb = new StringBuilder();
        for (var e : config.getEffects()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(String.valueOf(e.getEffectId()));
        }
        return sb.toString();
    }
}
