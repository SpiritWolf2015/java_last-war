package com.gzc.just.play.last.war.sceneserver.passive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffect;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;

/**
 * 被动技能运行时实例（对齐 C++ CSSPassiveSkill）。
 */
public class PassiveSkillInstance {

    /** 纯函数判定服务，由构造期传入。 */
    private final PassiveEffectService passiveEffectService;

    /** 单位运行态查询窄接口，由构造期传入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

                private final PassiveSkillConfig cfg;

    private final BattleEffectChainAccess effectChain;

    private final BattleNotifyGateway notifyGateway;

    private final UnitCapabilityProviderAccess capabilityProvider;

    /** 本场单位能力域访问回退服务，由效果运行时工厂下传。 */
    private final BattleUnitAccessFallbackService accessFallback;

    private long uniqueId;

    private GameUnit owner;

    private long lastEffectTimeMillis;

    private int triggerTimesCounter;

    private boolean expired;

    /** effectId -> effect instance（对齐 C++ Create/Reuse PassiveEffect by effectId）。 */
    /** 被动技能配置约束能力，由工厂传入。 */
    private final PassiveSkillConfigAccess passiveSkillConfigAccess;

    private final Map<Integer, PassiveEffect> passiveEffectInstances = new HashMap<>();

    /** keeped long-time effects（对齐 C++ m_lKeepedEffects[]）。 */
    private final List<PassiveEffect> keepedEffects = new ArrayList<>();

    public PassiveSkillInstance(PassiveSkillConfig cfg,
        BattleEffectChainAccess effectChain, BattleNotifyGateway notifyGateway,
        UnitCapabilityProviderAccess capabilityProvider,
                BattleUnitAccessFallbackService accessFallback,
            GameUnitQueryAccess gameUnitQueryAccess, PassiveEffectService passiveEffectService,
        PassiveSkillConfigAccess passiveSkillConfigAccess) {
        this.passiveSkillConfigAccess = passiveSkillConfigAccess;
        this.passiveEffectService = passiveEffectService;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.cfg = cfg;
        this.effectChain = effectChain;
        this.notifyGateway = notifyGateway;
        this.capabilityProvider = capabilityProvider;
        this.accessFallback = accessFallback;
        this.lastEffectTimeMillis = 0;
        this.triggerTimesCounter = 0;
        this.expired = false;
    }

    /** 解析本场战斗能力域，未下传回退服务时落到单位所属战斗。 */
    private BattleCombatAccess combatAccess(GameUnit unit) {
        return accessFallback != null ? accessFallback.getCombatAccess(unit) : unit.getBattleSession();
    }

    public PassiveSkillConfig getCfg() {
        return cfg;
    }

    public long getUniqueId() {
        return uniqueId;
    }

    public void setUniqueId(long uniqueId) {
        this.uniqueId = uniqueId;
    }

    public GameUnit getOwner() {
        return owner;
    }

    public void setOwner(GameUnit owner) {
        this.owner = owner;
    }

    public void markExpired() {
        this.expired = true;
    }

    public boolean isExpired() {
        return expired;
    }

    public void onAdd(long nowMillis) {
        if (effectChain == null || notifyGateway == null || owner == null || cfg == null) {
            return;
        }

        // 第五阶段 child 对象化：被动挂载后作为显式 `PassiveSightObject` 注册并跟随 owner 视野。
        if (cfg.isHasStartEffect() && uniqueId > 0) {
            effectChain.getSightSystem().registerPassiveSightObject(this);
        }

        List<Integer> start = cfg.getStartNextEffectIds();
        if (start != null && !start.isEmpty()) {
            effectChain.addEffectsFromCfg(start, owner, Collections.singletonList(owner), nowMillis);
        }

        // 对齐 C++：初始 lastEffectTime = now - cd（允许立刻触发）
        int cd = cfg.getCooldownMs();
        this.lastEffectTimeMillis = Math.max(0, nowMillis - Math.max(0, cd));
    }

    public void onRemove(long nowMillis) {
        if (effectChain == null || notifyGateway == null || owner == null || cfg == null) {
            return;
        }

        // 第五阶段 child 对象化：被动卸载时通过 `PassiveSightObject` 统一对 watcher Disappear。
        if (cfg.isHasStartEffect() && uniqueId > 0) {
            effectChain.getSightSystem().unregisterPassiveSightObject(this);
        }

        List<Integer> end = cfg.getEndNextEffectIds();
        if (end != null && !end.isEmpty()) {
            effectChain.addEffectsFromCfg(end, owner, Collections.singletonList(owner), nowMillis);
        }

        // 清理长时被动效果
        keepedEffects.clear();
        passiveEffectInstances.clear();
    }

    /**
     * 对齐 C++ `CSSPassiveSkill::OnHeartBeat`：驱动 keeped long-time passive effects。
     */
    public void onHeartBeat(long nowMillis, int tickSpan) {
        if (expired) {
            return;
        }
        if (keepedEffects.isEmpty()) {
            return;
        }

        List<PassiveEffect> snapshot = new ArrayList<>(keepedEffects);
        for (PassiveEffect e : snapshot) {
            if (e == null) {
                keepedEffects.remove(null);
                continue;
            }
            if (!e.isLongTimeEffect()) {
                keepedEffects.remove(e);
                continue;
            }
            e.onHeartBeat(nowMillis, tickSpan);
            if (e.isFinished()) {
                keepedEffects.remove(e);
            }
        }
    }

    public void trigger(PassiveSkillTriggerType type,
        GameUnit triggerTarget,
        int para1,
        int para2,
        int para3,
        long nowMillis,
        Random rng) {
        if (expired) {
            return;
        }
        if (cfg == null || owner == null || effectChain == null || notifyGateway == null) {
            return;
        }
        if (type == null || type == PassiveSkillTriggerType.NONE) {
            return;
        }

        // 死亡检测：死亡时不触发（除非配置允许）
        if (owner.isDead() && !cfg.isEffectWhenDead()) {
            return;
        }

        // 触发目标过滤：Building/Hero/Monster
        if (!isTargetAffectedByConfig(triggerTarget)) {
            return;
        }

        // 冷却检查

        int cd = cfg.getCooldownMs();
        if (cd > 0) {
            if (nowMillis < (lastEffectTimeMillis + cd)) {
                return;
            }
        }

        // 概率触发
        int rate = cfg.getTriggerRatePermille();
        if (rate > 0 && rate < 1000) {
            Random rr = (rng != null) ? rng : java.util.concurrent.ThreadLocalRandom.current();
            int r = rr.nextInt(1000);

            if (r >= rate) {
                return;
            }
        }

        // 资源消耗检查（对齐 C++：仅 Hero 检查/扣除 ConsumeCP/HP/MP）
        int consumeCp = cfg.getConsumeCp();
        int consumeMp = cfg.getConsumeMp();
        int consumeHp = cfg.getConsumeHp();
        if (gameUnitQueryAccess.isHero(owner)) {
            if (consumeCp > 0 && owner.getPersonalCp() < consumeCp) {
                return;
            }
            if (consumeMp > 0 && owner.getCurrentMana() < consumeMp) {
                return;
            }
            if (consumeHp > 0 && owner.getCurrentHealth() < consumeHp) {
                return;
            }
        }

        // 触发频率：每 N 次事件触发一次
        int interval = Math.max(1, cfg.getTriggerInterval());
        triggerTimesCounter++;
        if (triggerTimesCounter < interval) {
            return;
        }
        triggerTimesCounter = 0;

        // 扣除资源（仅 Hero；对齐 C++）
        if (gameUnitQueryAccess.isHero(owner)) {
            if (consumeCp > 0) {
                combatAccess(owner).changePersonalCp(owner, -consumeCp);
                notifyGateway.notifyCurCp(owner.getObjectId(), owner.getPersonalCp(), owner.getTeamCp());
            }
            if (consumeMp > 0) {
                combatAccess(owner).restoreMana(owner, -consumeMp);
            }
            if (consumeHp > 0) {
                combatAccess(owner).takeFinalDamage(owner, consumeHp, owner);
            }
        }

        // 刷新 CD
        if (cd > 0) {
            lastEffectTimeMillis = nowMillis;
        }

        if (cfg.isHasReleaseEffect() || cfg.isSendCooldown()) {
            int timeLeft = Math.max(0, (int) ((lastEffectTimeMillis + Math.max(0, cd)) - nowMillis));
            notifyGateway.notifyPassitiveSkillRelease(owner.getObjectId(), cfg.getPassiveSkillId(), timeLeft);
        }

        // 选择目标

        List<GameUnit> selected = new ArrayList<>(2);
        PassiveSkillTargetType targetType = cfg.getTargetType();
        if (targetType == PassiveSkillTargetType.TRIGGER) {
            if (triggerTarget != null) {
                selected.add(triggerTarget);
            }
        } else if (targetType == PassiveSkillTargetType.BOTH) {
            selected.add(owner);
            if (triggerTarget != null && triggerTarget != owner) {
                selected.add(triggerTarget);
            }
        } else {
            selected.add(owner);
        }

        // 3) 触发“模块链效果”（主动效果复用）
        List<Integer> next = cfg.getTriggerNextEffectIds();
        if (next != null && !next.isEmpty() && !selected.isEmpty()) {
            for (GameUnit t : selected) {
                if (t == null) {
                    continue;
                }
                effectChain.addEffectsFromCfg(next, owner, Collections.singletonList(t), nowMillis);
            }
        }

        // 4) 触发“被动效果对象”（SSPassitiveEffect_*）
        List<PassiveEffectConfig> peList = passiveSkillConfigAccess.getPassiveEffects(cfg);
        if (!peList.isEmpty()) {
            for (PassiveEffectConfig pec : peList) {
                if (pec == null) {
                    continue;
                }
                int effectId = pec.getEffectId();
                if (effectId <= 0) {
                    continue;
                }

                PassiveEffect pe = passiveEffectInstances.get(effectId);
                if (pe == null) {
                    pe = passiveEffectService.create(pec, owner, capabilityProvider, accessFallback);
                    if (pe == null) {
                        continue;
                    }
                    passiveEffectInstances.put(effectId, pe);
                }

                pe.trigger(owner, triggerTarget, para1, para2, para3, nowMillis);

                if (pe.isLongTimeEffect() && !pe.isFinished() && !keepedEffects.contains(pe)) {
                    keepedEffects.add(pe);
                }
            }
        }

    }

    private boolean isTargetAffectedByConfig(GameUnit triggerTarget) {
        if (triggerTarget == null) {
            return true;
        }

        GameObjectType type = triggerTarget.getObjectType();
        if (type == GameObjectType.BUILDING && !cfg.isAffectBuilding()) {
            return false;
        }
        if (gameUnitQueryAccess.isHero(triggerTarget) && !cfg.isAffectHero()) {
            return false;
        }
        boolean isMonsterLike = type == GameObjectType.MONSTER || type == GameObjectType.NPC;
        if (isMonsterLike && !cfg.isAffectMonster()) {
            return false;
        }
        return true;
    }
}
