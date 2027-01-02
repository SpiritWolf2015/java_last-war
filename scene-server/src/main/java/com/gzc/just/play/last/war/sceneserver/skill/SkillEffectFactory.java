package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifierSpec;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeModifier;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.effect.HealEffect;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;

/**
 * 技能效果工厂类
 *
 * 根据效果配置创建对应的效果实例
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class SkillEffectFactory {
    private static final Logger LOGGER = LoggerFactory.getLogger(SkillEffectFactory.class);

    private UnitCapabilityProviderAccess capabilityProvider;

    /** 本场战斗的单位能力域访问回退服务，由装配期绑定，供创建的技能效果取用。 */
    private BattleUnitAccessFallbackService accessFallback;

    /** 本场属性计算服务，由装配期绑定，供伤害效果取用。 */
    private AttributeService attributeService;

    /** 场景对象读写窄接口，由装配期绑定。 */
    private GameObjectAccess gameObjectAccess;

    /** 战斗数学纯函数服务，由装配期绑定。 */
    private BattleMathService battleMathService;

    /** 本场战斗的伤害计算服务，由装配期逐级绑定，供伤害效果取用。 */
    private DamageService damageService;

    /**
     * 装配期绑定本场战斗的单位能力域访问回退服务，并经它取得能力域提供者。
     *
     * @param accessFallback 本场战斗由图构造的访问回退服务
     */
    public void bindAccessFallback(BattleUnitAccessFallbackService accessFallback) {
        this.accessFallback = accessFallback;
        if (accessFallback != null) {
            bindCapabilityProvider(accessFallback.capabilityProvider());
        }
    }

    /** 装配期绑定本场战斗的伤害计算服务，供伤害效果取用。 */
    public void bindDamageService(DamageService damageService) {
        this.damageService = damageService;
    }

    /** 装配期绑定本场属性计算服务。 */
    public void bindAttributeService(AttributeService attributeService) {
        this.attributeService = attributeService;
    }

    /** 装配期绑定场景对象读写窄接口。 */
    public void bindGameObjectAccess(GameObjectAccess gameObjectAccess) {
        this.gameObjectAccess = gameObjectAccess;
    }

    /** 装配期绑定战斗数学纯函数服务。 */
    public void bindBattleMathService(BattleMathService battleMathService) {
        this.battleMathService = battleMathService;
    }

    /**
     * 读取本场单位能力域访问回退服务，供创建的技能效果取用。
     *
     * @return 本场访问回退服务，未走装配期绑定时为 null
     */
    public BattleUnitAccessFallbackService accessFallback() {
        return accessFallback;
    }

    /**
     * 读取单位 BUFF 管理器；standalone（未走装配期绑定）时按访问回退服务的等价语义
     * 回落到单位所属战斗上下文。
     *
     * @param unit 目标单位
     * @return 单位 BUFF 管理器；无本场能力域提供者时为 null
     */
    public BuffManagerAccess buffManagerFor(GameUnit unit) {
        if (accessFallback != null) {
            return accessFallback.getBuffManager(unit);
        }
        BattleCapabilityBundle session = unit == null ? null : unit.getBattleSession();
        UnitCapabilityProviderAccess provider = session == null ? null : session.capabilityProvider();
        return provider != null ? provider.getBuffManager(unit) : null;
    }

    /** 装配期绑定本场战斗的能力域提供者。 */
    public void bindCapabilityProvider(UnitCapabilityProviderAccess capabilityProvider) {
        this.capabilityProvider = capabilityProvider;
    }

    /**
     * 创建技能效果
     */
    public SkillEffect createEffect(EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        if (config == null || caster == null || targets == null) {
            return null;
        }

        try {
            // 对齐 C++ `CSSEffectMgr::CanEffectBeTriggered`：按触发概率决定是否创建效果实例。
            // Java 侧 triggerChance 取值约定为 [0,1]。
            float chance = config.getTriggerChance();
            if (chance <= 0f) {
                return null;
            }
            BattleIdentityAccess identity = caster.getBattleSession();
            java.util.Random rng =
                (identity != null) ? identity.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
            if (chance < 1.0f && rng.nextFloat() > chance) {
                return null;
            }

            // triggerDelay/延迟命中：由 battle 级 EffectMgr 负责调度（waiting 队列 -> active 队列）。
            SkillEffect effect = createEffectInternal(config, caster, targets, currentTime);
            if (effect != null) {
                effect.bindAccessFallback(accessFallback);
            }
            return effect;

        } catch (Exception e) {
            LOGGER.error("Failed to create skill effect: effectId={}, effectName={}",
                config.getEffectId(), config.getEffectName(), e);
            return null;
        }
    }

    /**
     * 创建“立即触发”的效果实例（不处理 triggerDelay）。
     */
    private SkillEffect createEffectInternal(EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime) {
        EffectType effectType = config.getEffectType();
        if (effectType == EffectType.DAMAGE) {
            return new DamageEffect(config, caster, targets, currentTime, accessFallback(), damageService,
                attributeService);
        }
        if (effectType == EffectType.HEAL) {
            return new HealEffect(config, caster, targets, currentTime, accessFallback(), battleMathService);
        }
        if (effectType == EffectType.BUFF || effectType == EffectType.DEBUFF || effectType == EffectType.CONTROL) {
            return new BuffSkillEffect(this, config, caster, targets, currentTime);
        }
        if (effectType == EffectType.RANGE) {
            return new com.gzc.just.play.last.war.sceneserver.effect.RangeEffect(config, caster, targets,
                currentTime, gameObjectAccess, battleMathService);
        }
        if (effectType == EffectType.FLY) {
            return new com.gzc.just.play.last.war.sceneserver.effect.FlyEffect(config, caster, targets,
                currentTime, accessFallback(), gameObjectAccess, battleMathService);
        }
        if (effectType == EffectType.LEADING) {
            return new com.gzc.just.play.last.war.sceneserver.effect.LeadingEffect(config, caster, targets,
                currentTime, capabilityProvider);
        }
        if (effectType == EffectType.LINK) {
            return new com.gzc.just.play.last.war.sceneserver.effect.LinkEffect(config, caster, targets,
                currentTime, gameObjectAccess);
        }
        if (effectType == EffectType.SWITCH) {
            return new com.gzc.just.play.last.war.sceneserver.effect.SwitchEffect(config, caster, targets,
                currentTime);
        }
        if (effectType == EffectType.PURIFY) {
            return new PurifySkillEffect(this, config, caster, targets, currentTime);
        }
        if (effectType == EffectType.SUMMON) {
            return new SummonSkillEffect(this, config, caster, targets, currentTime, capabilityProvider);
        }
        if (effectType == EffectType.MOVE) {
            return new MoveSkillEffect(this, config, caster, targets, currentTime);
        }
        if (effectType == EffectType.TELEPORT) {
            return new TeleportSkillEffect(this, config, caster, targets, currentTime);
        }
        if (effectType == EffectType.SHIELD) {
            return new ShieldSkillEffect(this, config, caster, targets, currentTime);
        }
        LOGGER.warn("Unknown effect type: {}", config.getEffectType());
        return null;
    }

    boolean isTargetAllowed(EffectConfig cfg, GameUnit caster, GameUnit target) {
        return cfg != null && cfg.isTargetAllowed(caster, target);
    }

    int computeShieldAmount(EffectConfig cfg, GameUnit caster, GameUnit target) {
        if (cfg == null || target == null) {
            return 0;
        }

        float base = cfg.getBaseValue();

        // 百分比护盾：baseValue 既支持 [0,1] 比例，也支持 [0,100] 百分比。
        if (cfg.isPercentage()) {
            double pct = base;
            double ratio = (pct <= 1.0) ? pct : (pct / 100.0);
            return Math.max(0, (int) Math.round(target.getMaxHealth() * ratio));
        }

        // 非百分比：允许按 caster 属性做加法/乘法加成（复用 AttributeService 的 modifier 语义）。
        GameUnit unitForAttr = caster != null ? caster : target;
        float v = accessFallback.attributeService().calculateFinalAttribute(
            base,
            toAttributeModifiers(cfg.getAdditiveModifiers()),
            toAttributeModifiers(cfg.getMultiplicativeModifiers()),
            unitForAttr);
        return Math.max(0, Math.round(v));
    }

    private List<AttributeModifierSpec> toAttributeModifiers(
        List<EffectAttributeModifier> source) {
        if (source == null || source.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        List<AttributeModifierSpec> list = new ArrayList<>(source.size());
        for (EffectAttributeModifier m : source) {
            if (m == null) {
                continue;
            }
            list.add(new AttributeModifierSpec(m.getAttributeType(), m.getCoefficient()));
        }
        return list;
    }

}
