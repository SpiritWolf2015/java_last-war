package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.skill.SkillType;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadFormatException;
import com.gzc.just.play.last.war.common.config.cs.SNextSkillEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.google.protobuf.ByteString;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.ArrayList;


/**
 * 技能配置管理器
 * 
 * 负责加载、管理和提供技能配置数据
 * 对应C++中的SSSkillCfgMgr
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
@Component
public class SkillConfigManager {

    /** 配置 payload 编解码器（CS 与 SS 共用，见 ConfigPayloadCodec） */
    @Autowired
    private ConfigPayloadCodec codec;
    
    private static final Logger log = LoggerFactory.getLogger(SkillConfigManager.class);
    
    // 技能配置缓存
    private final Map<Integer, SkillConfig> skillConfigs = new ConcurrentHashMap<>();

    /**
     * effectId -> EffectConfig 索引（对齐 C++ 侧“通过 effectId 创建效果/展开链”的使用方式）。
     */
    private final Map<Integer, EffectConfig> effectConfigs = new ConcurrentHashMap<>();
    
    // 按类型分组的技能配置
    private final Map<SkillType, List<SkillConfig>> skillsByType = new ConcurrentHashMap<>();
    
    public SkillConfigManager() {
        initializeDefaultConfigs();
    }
    
    /**
     * 初始化默认配置
     */
    private void initializeDefaultConfigs() {
        // 创建一些示例技能配置
        createDefaultSkillConfigs();
        log.info("Initialized SkillConfigManager: loaded {} skill configs", skillConfigs.size());
    }
    
    /**
     * 创建默认技能配置
     */
    private void createDefaultSkillConfigs() {
        // 1. 普通攻击
        SkillConfig normalAttack = new SkillConfig(1001, "普通攻击");
        normalAttack.setSkillType(SkillType.NORMAL_ATTACK);
        normalAttack.setPrepareDuration(200);
        normalAttack.setReleaseDuration(100);
        normalAttack.setCooldownTime(1000);
        normalAttack.setCastRange(150);
        normalAttack.setManaCost(0);
        normalAttack.setCanTargetEnemy(true);
        normalAttack.setRequiresTarget(true);
        
        // 添加伤害效果
        EffectConfig damageEffect = new EffectConfig();
        damageEffect.setEffectId(10011);
        damageEffect.setEffectType(EffectConfig.EffectType.DAMAGE);
        damageEffect.setEffectName("普通攻击伤害");
        damageEffect.setDamageType(EffectConfig.DamageType.PHYSICAL);
        damageEffect.setBaseValue(100);
        damageEffect.setCanCrit(true);
        damageEffect.setBlastRatePermille(0);
        damageEffect.setBlastDamageRatePermille(0);
        damageEffect.setCanDodge(true);

        
        // 添加物理攻击力加成
        EffectConfig.AttributeModifier attackModifier = new EffectConfig.AttributeModifier(
            EffectConfig.AttributeType.PHYSICAL_ATTACK, 1.0f, false);
        damageEffect.addAdditiveModifier(attackModifier);
        
        normalAttack.addEffect(damageEffect);
        addSkillConfig(normalAttack);
        
        // 2. 火球术
        SkillConfig fireball = new SkillConfig(2001, "火球术");
        fireball.setSkillType(SkillType.SINGLE_TARGET);
        fireball.setPrepareDuration(800);
        fireball.setReleaseDuration(200);
        fireball.setCooldownTime(3000);
        fireball.setCastRange(400);
        fireball.setManaCost(50);
        fireball.setCanTargetEnemy(true);
        fireball.setRequiresTarget(true);
        
        // 添加魔法伤害效果
        EffectConfig magicDamage = new EffectConfig();
        magicDamage.setEffectId(20011);
        magicDamage.setEffectType(EffectConfig.EffectType.DAMAGE);
        magicDamage.setEffectName("火球伤害");
        magicDamage.setDamageType(EffectConfig.DamageType.MAGIC);
        magicDamage.setBaseValue(200);
        // 对齐 C++：技能暴击依赖 effect 自身配置（blastRate/blastDamage）。
        magicDamage.setCanCrit(true);
        magicDamage.setBlastRatePermille(200);          // 20%（示例值）
        magicDamage.setBlastDamageRatePermille(0);      // 基准 2.0 倍

        
        // 添加魔法攻击力加成
        EffectConfig.AttributeModifier magicModifier = new EffectConfig.AttributeModifier(
            EffectConfig.AttributeType.MAGIC_ATTACK, 1.5f, false);
        magicDamage.addAdditiveModifier(magicModifier);
        
        // 命中后追加 DOT（演示 AddEffectsFromCfg 链式展开的最小闭环）
        EffectConfig burnDot = new EffectConfig();
        burnDot.setEffectId(20012);
        burnDot.setEffectType(EffectConfig.EffectType.DAMAGE);
        burnDot.setEffectCategory(EffectConfig.EffectCategory.OVER_TIME);
        burnDot.setEffectName("火球灼烧(DOT)");
        burnDot.setDamageType(EffectConfig.DamageType.MAGIC);
        burnDot.setDuration(3000);
        burnDot.setIntervalTime(1000);
        burnDot.setBaseValue(50);
        burnDot.setCanCrit(false);

        registerEffectConfig(burnDot);

        magicDamage.addHitNextEffectId(20012);

        fireball.addEffect(magicDamage);
        addSkillConfig(fireball);

        
        // 3. 治疗术
        SkillConfig heal = new SkillConfig(3001, "治疗术");
        heal.setSkillType(SkillType.HEAL);
        heal.setPrepareDuration(500);
        heal.setReleaseDuration(100);
        heal.setCooldownTime(2000);
        heal.setCastRange(300);
        heal.setManaCost(30);
        heal.setCanTargetAlly(true);
        heal.setCanTargetSelf(true);
        heal.setRequiresTarget(true);
        
        // 添加治疗效果
        EffectConfig healEffect = new EffectConfig();
        healEffect.setEffectId(30011);
        healEffect.setEffectType(EffectConfig.EffectType.HEAL);
        healEffect.setEffectName("治疗");
        healEffect.setBaseValue(150);
        
        // 添加魔法攻击力加成
        EffectConfig.AttributeModifier healModifier = new EffectConfig.AttributeModifier(
            EffectConfig.AttributeType.MAGIC_ATTACK, 0.8f, false);
        healEffect.addAdditiveModifier(healModifier);
        
        heal.addEffect(healEffect);
        addSkillConfig(heal);
        
        // 4. 火焰风暴（AOE技能）
        SkillConfig flameStorm = new SkillConfig(4001, "火焰风暴");
        flameStorm.setSkillType(SkillType.AOE);
        flameStorm.setPrepareDuration(1200);
        flameStorm.setReleaseDuration(300);
        flameStorm.setLastingDuration(3000);
        flameStorm.setCooldownTime(8000);
        flameStorm.setCastRange(500);
        flameStorm.setEffectRange(200);
        flameStorm.setMaxTargets(5);
        flameStorm.setManaCost(100);
        flameStorm.setCanTargetEnemy(true);
        flameStorm.setRequiresTarget(false);
        flameStorm.setIntervalTime(1000);
        
        // 初始爆炸伤害
        EffectConfig initialDamage = new EffectConfig();
        initialDamage.setEffectId(40011);
        initialDamage.setEffectType(EffectConfig.EffectType.DAMAGE);
        initialDamage.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        initialDamage.setEffectName("火焰风暴初始伤害");
        initialDamage.setDamageType(EffectConfig.DamageType.MAGIC);
        initialDamage.setBaseValue(300);
        initialDamage.setCanCrit(false);

        
        EffectConfig.AttributeModifier initialModifier = new EffectConfig.AttributeModifier(
            EffectConfig.AttributeType.MAGIC_ATTACK, 2.0f, false);
        initialDamage.addAdditiveModifier(initialModifier);
        
        flameStorm.addEffect(initialDamage);
        
        // 持续伤害（间隔效果）
        EffectConfig dotDamage = new EffectConfig();
        dotDamage.setEffectId(40012);
        dotDamage.setEffectType(EffectConfig.EffectType.DAMAGE);
        dotDamage.setEffectCategory(EffectConfig.EffectCategory.OVER_TIME);
        dotDamage.setEffectName("火焰风暴持续伤害");
        dotDamage.setDamageType(EffectConfig.DamageType.MAGIC);
        dotDamage.setBaseValue(100);
        dotDamage.setCanCrit(false);

        
        EffectConfig.AttributeModifier dotModifier = new EffectConfig.AttributeModifier(
            EffectConfig.AttributeType.MAGIC_ATTACK, 0.5f, false);
        dotDamage.addAdditiveModifier(dotModifier);
        
        flameStorm.addIntervalEffect(dotDamage);
        addSkillConfig(flameStorm);
        
        // 5. 力量祝福（Buff技能）
        SkillConfig strengthBless = new SkillConfig(5001, "力量祝福");
        strengthBless.setSkillType(SkillType.BUFF);
        strengthBless.setPrepareDuration(300);
        strengthBless.setReleaseDuration(100);
        strengthBless.setCooldownTime(15000);
        strengthBless.setCastRange(200);
        strengthBless.setManaCost(40);
        strengthBless.setCanTargetAlly(true);
        strengthBless.setCanTargetSelf(true);
        strengthBless.setRequiresTarget(true);
        
        // 添加Buff效果
        EffectConfig buffEffect = new EffectConfig();
        buffEffect.setEffectId(50011);
        buffEffect.setEffectType(EffectConfig.EffectType.BUFF);
        buffEffect.setEffectName("力量祝福");
        buffEffect.setDuration(30000); // 30秒
        buffEffect.setBuffType(EffectConfig.BuffType.ATTACK_BOOST);
        buffEffect.setBaseValue(50); // 增加50点攻击力
        
        strengthBless.addEffect(buffEffect);
        addSkillConfig(strengthBless);
    }
    
    /**
     * 添加技能配置
     */
    public void addSkillConfig(SkillConfig config) {
        if (config == null) {
            return;
        }

        skillConfigs.put(config.getSkillId(), config);

        // 建立 effectId -> EffectConfig 索引（用于 AddEffectsFromCfg）。
        indexEffectConfigs(config);

        // 按类型分组；若同 skillId 被重新加载，先移除旧索引，避免重复。
        for (List<SkillConfig> configs : skillsByType.values()) {
            configs.removeIf(existing -> existing != null && existing.getSkillId() == config.getSkillId());
        }
        SkillType type = config.getSkillType();
        skillsByType.computeIfAbsent(type, k -> new ArrayList<>()).add(config);

        log.debug("Added skill config: name={}, skillId={}", config.getSkillName(), config.getSkillId());
    }

    
    /**
     * 获取技能配置
     */
    public SkillConfig getSkillConfig(int skillId) {
        SkillConfig cfg = skillConfigs.get(skillId);
        hydrateSkillConfigEffects(cfg);
        return cfg;
    }
    
    /**
     * 获取指定类型的所有技能配置
     */
    public List<SkillConfig> getSkillsByType(SkillType type) {
        List<SkillConfig> configs = skillsByType.getOrDefault(type, new ArrayList<>());
        for (SkillConfig cfg : configs) {
            hydrateSkillConfigEffects(cfg);
        }
        return configs;
    }
    
    /**
     * 获取所有技能配置
     */
    public Map<Integer, SkillConfig> getAllSkillConfigs() {
        for (SkillConfig cfg : skillConfigs.values()) {
            hydrateSkillConfigEffects(cfg);
        }
        return new ConcurrentHashMap<>(skillConfigs);
    }


    /**
     * 通过 effectId 获取效果配置。
     * <p>
     * 用于对齐 C++ `CreateSkillEffect(effectId)` / `AddEffectsFromCfg(modelList, ...)` 这类链式展开调用。
     */
    public EffectConfig getEffectConfig(int effectId) {
        if (effectId <= 0) {
            return null;
        }
        return effectConfigs.get(effectId);
    }

    /**
     * 注册一个“独立效果配置”（不挂在任何 SkillConfig 上）。
     * <p>
     * 对齐 C++：effect 配置来源通常是独立表（不是必须内嵌在技能配置里）。
     */
    public void registerEffectConfig(EffectConfig cfg) {
        if (cfg == null) {
            return;
        }
        int id = cfg.getEffectId();
        if (id <= 0) {
            return;
        }
        effectConfigs.put(id, cfg);
    }

    /**
     * 对齐 C++：CS 下发 `NotifyNewSkillCfgList`，cfg[i] 为二进制 struct `SSNewSkillCfg`。
     * <p>
     * 这里只承载主动技能主配置本体；具体 effect 结构仍由 `NotifySkillModel*CfgList` 独立下发并通过
     * `effectModelIds -> EffectConfig` 延迟 hydration。
     */
    public void loadNewSkillCfgList(CSToSS.NotifyNewSkillCfgList msg) {
        if (msg == null) {
            return;
        }

        skillConfigs.clear();
        skillsByType.clear();

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSNewSkillCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSNewSkillCfg.class);
            } catch (ConfigPayloadFormatException e) {
                log.error("[SkillConfig] failed to decode NewSkillCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            SkillConfig parsed = toSkillConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            addSkillConfig(parsed);
            ok++;
        }

        log.info("Load NewSkillCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /** SSNewSkillCfg → SkillConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private SkillConfig toSkillConfig(SSNewSkillCfg src) {
        if (src == null || src.skillID <= 0) {
            return null;
        }

        int skillId = src.skillID;
        int skillTypeCode = src.skillType;
        boolean normalAttack = src.ifNomalAttack;
        int upgradeLevel = src.upgradeLevel;
        int releaseWayCode = src.releaseWay;
        int useMp = src.useMP;
        int useHp = src.useHP;
        int useCp = src.useCP;
        int prepareMs = src.prepareMilsec;
        int cooldownMs = src.coolDown;
        int releaseMs = src.releaseMilsec;
        int lastMs = src.skillLastTime;
        float releaseDist = src.releaseDist;
        boolean affectBuilding = src.ifAffectBuilding;
        boolean affectHero = src.ifAffectHero;
        boolean affectMonster = src.ifAffectMonster;
        // 【待确认】C++ 结构体里没有独立的 bIsInstant 字段，这里沿用 bIfImpact 作为瞬发判据
        int targetCateCode = src.skillTargetCate;
        boolean instant = src.ifImpact;

        NextListParsed rootEffects = parseNextList(src.skillModelList);

        SkillConfig cfg = new SkillConfig(skillId, "Skill#" + skillId);
        cfg.setSkillType(normalAttack ? SkillType.NORMAL_ATTACK.getCode() : skillTypeCode);
        // 对齐 C++ SSNewSkillCfg::bIfNomalAttack：单位普攻技能靠这个标志位识别，
        // 不能只看 skillType（C++ ESkillType 的 1 是 ESkillType_Plus，会和普攻撞车）。
        cfg.setNormalAttack(normalAttack);

        cfg.setSkillLevel(Math.max(0, upgradeLevel));
        cfg.setManaCost(Math.max(0, useMp));
        cfg.setHealthCost(Math.max(0, useHp));
        cfg.setConsumeCp(Math.max(0, useCp));
        cfg.setPrepareDuration(Math.max(0, prepareMs));
        cfg.setReleaseDuration(Math.max(0, releaseMs));
        cfg.setLastingDuration(Math.max(0, lastMs));
        cfg.setCooldownTime(Math.max(0, cooldownMs));
        cfg.setCastRange(Math.max(0f, releaseDist));
        cfg.setReleaseWay(releaseWayCode);
        cfg.setSkillTargetCate(targetCateCode);
        cfg.setAffectBuilding(affectBuilding);
        cfg.setAffectHero(affectHero);
        cfg.setAffectMonster(affectMonster);
        cfg.setInstant(instant);
        cfg.setRequiresTargetPreservingTargetCate(
                cfg.getReleaseWay() != SkillConfig.ReleaseWay.NO_TARGET
                        && cfg.getEffectiveSkillTargetCate() != SkillConfig.SkillTargetCate.SELF);
        if (rootEffects != null && rootEffects.ids != null && !rootEffects.ids.isEmpty()) {
            cfg.setEffectModelIds(rootEffects.ids);
        }

        return cfg;
    }

    private void hydrateSkillConfigEffects(SkillConfig cfg) {
        if (cfg == null) {
            return;
        }
        List<Integer> effectIds = cfg.getEffectModelIds();
        if (effectIds == null || effectIds.isEmpty()) {
            return;
        }

        List<EffectConfig> hydrated = new ArrayList<>(effectIds.size());
        for (Integer effectId : effectIds) {
            if (effectId == null || effectId <= 0) {
                continue;
            }
            EffectConfig effectCfg = effectConfigs.get(effectId);
            if (effectCfg != null) {
                hydrated.add(effectCfg);
            }
        }
        cfg.setEffects(hydrated);
    }

    // ==================== C++ 表配置加载：NotifySkillModelAccountCfgCfgList（二进制 struct） ====================


    /**
     * 对齐 C++：CS 下发 `NotifySkillModelAccountCfgCfgList`，cfg[i] 为 `SSkillModelAccountCfg` 的二进制内存块。
     * <p>
     * 目前先落地“结算模块(Account/Caculate)”所需的核心字段：
     * - `SEffectInfo.n32EffectBaseValue`
     * - `SEffectInfo.eEffectAddCacuCate[] + eEffectAddCacuValue[]`
     * - `SEffectInfo.eEffectMultCacuCate[] + eEffectMultCacuValue[]`
     * - `SSkillEffectlBaseCfg.asSkillModelList[]` -> `EffectConfig.hitNextEffectIds`
     */
    public void loadSkillModelAccountCfgList(CSToSS.NotifySkillModelAccountCfgCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelAccountCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelAccountCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelMoveCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelMoveCfgList`，cfg[i] 为二进制 struct `SSkillModelMoveCfg`。
     * <p>
     * 关键字段：
     * - `SSkillModelMoveCfg.eMoveType/eMovedTargetType/eMoveToTargetType/n32Angle/n32Distance/n32Speed`
     * - `SSkillEffectlBaseCfg.asSkillModelList[]` -> Move 的“结束链”（在 C++ MoveEffect 正常结束时触发）
     */
    public void loadSkillModelMoveCfgList(CSToSS.NotifySkillModelMoveCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelMoveCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelMoveCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelEmitCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelEmitCfgList`，cfg[i] 为二进制 struct `SSkillModelEmitCfg`。
     */
    public void loadSkillModelEmitCfgList(CSToSS.NotifySkillModelEmitCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelEmitCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelEmitCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelRangeCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelRangeCfgList`，cfg[i] 为二进制 struct `SSkillModelRangeCfg`。
     */
    public void loadSkillModelRangeCfgList(CSToSS.NotifySkillModelRangeCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelRangeCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelRangeCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelLeadingCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelLeadingCfgList`，cfg[i] 为二进制 struct `SSkillModelLeadingCfg`。
     */
    public void loadSkillModelLeadingCfgList(CSToSS.NotifySkillModelLeadingCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelLeadingCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelLeadingCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelBufCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelBufCfgList`，cfg[i] 为二进制 struct `SSkillModelBufCfg`。
     */
    public void loadSkillModelBufCfgList(CSToSS.NotifySkillModelBufCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelBufCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelBufCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelSummonCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelSummonCfgList`，cfg[i] 为二进制 struct `SSkillModuleSummonCfg`。
     */
    public void loadSkillModelSummonCfgList(CSToSS.NotifySkillModelSummonCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelSummonCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelSummonCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelSwitchCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelSwitchCfgList`，cfg[i] 为二进制 struct `SSkillModelSwitchCfg`。
     */
    public void loadSkillModelSwitchCfgList(CSToSS.NotifySkillModelSwitchCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelSwitchCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelSwitchCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelPurificationCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelPurificationCfgList`，cfg[i] 为二进制 struct `SSkillModelPurificationCfg`。
     */
    public void loadSkillModelPurificationCfgList(CSToSS.NotifySkillModelPurificationCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelPurificationCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelPurificationCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelLinkCfgList（二进制 struct） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelLinkCfgList`，cfg[i] 为二进制 struct `SSkillModelLinkCfg`。
     */
    public void loadSkillModelLinkCfgList(CSToSS.NotifySkillModelLinkCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            EffectConfig parsed = parseSkillModelLinkCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfig(parsed);
            ok++;
        }

        log.info("Load SkillModelLinkCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }


    // C++ 常量：c_n32MaxNextSkillEffectCfgNum / c_n32MaxDependSkillEffectCfgNum / c_n32MaxEffectCaculateCateNum

    private static final int C_MAX_NEXT = 16;
    private static final int C_MAX_DEPEND = 16;
    private static final int C_MAX_CACU = 16;

    // C++ 结构：SSNextSkillEffectCfg = UINT32 + INT32 + INT32[16]
    private static final int C_NEXT_EFFECT_CFG_BYTES = 4 + 4 + (4 * C_MAX_DEPEND); // 72

    // C++ 结构：SSkillEffectlBaseCfg 的“固定字段”到 asSkillModelList 之前
    // UINT32 + INT32 + BOOLEAN(+pad) + INT32 + BOOLEAN*5(+pad) + INT32 + INT32 + INT32
    private static final int C_BASE_FIXED_BYTES = 36;

    private static final int C_BASE_CFG_BYTES = C_BASE_FIXED_BYTES + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT); // 1188

    // C++ 结构：SEffectInfo
    // - 4 + 4 + 4: eEffectCate/baseValue/effectRate
    // - 64*4: AddCate/AddVal/MultCate/MultVal
    // - 4:  BOOLEAN bIfBlastAttack + padding
    // - 4 + 4: n32BlastAttPercent/n32BlastAttRate
    private static final int C_EFFECT_INFO_BYTES =
            4 + 4 + 4
                    + (4 * C_MAX_CACU) + (4 * C_MAX_CACU) + (4 * C_MAX_CACU) + (4 * C_MAX_CACU)
                    + 4 + 4 + 4; // 280


    private static final int C_ACCOUNT_CFG_BYTES = C_BASE_CFG_BYTES + C_EFFECT_INFO_BYTES; // 1468

    // C++ 结构：SSkillModelMoveCfg = SSkillEffectlBaseCfg + 9*INT32
    private static final int C_MOVE_CFG_BYTES = C_BASE_CFG_BYTES + (9 * 4); // 1224

    // C++ 结构：SSkillModelLeadingCfg = SSkillEffectlBaseCfg + INT32 + BOOLEAN(+pad)
    private static final int C_LEADING_CFG_BYTES = C_BASE_CFG_BYTES + 8; // 1196

    // C++ 结构：SSkillModelEmitCfg = SSkillEffectlBaseCfg + 52 bytes
    private static final int C_EMIT_CFG_BYTES = C_BASE_CFG_BYTES + 52; // 1240

    // C++ 结构：SSkillModelRangeCfg = SSkillEffectlBaseCfg + 84 bytes
    private static final int C_RANGE_CFG_BYTES = C_BASE_CFG_BYTES + 84; // 1272

    // C++ 结构：SSkillModuleSummonCfg = SSkillEffectlBaseCfg + 68 bytes
    private static final int C_SUMMON_CFG_BYTES = C_BASE_CFG_BYTES + 68; // 1256

    // C++ 结构：SSkillModelSwitchCfg = SSkillEffectlBaseCfg + 76 bytes
    private static final int C_SWITCH_CFG_BYTES = C_BASE_CFG_BYTES + 76; // 1264

    // C++ 结构：SSkillModelPurificationCfg = SSkillEffectlBaseCfg + 84 bytes
    private static final int C_PURIFICATION_CFG_BYTES = C_BASE_CFG_BYTES + 84; // 1272

    // C++ 结构：SSkillModelLinkCfg = SSkillEffectlBaseCfg + 2336 bytes
    private static final int C_LINK_CFG_BYTES = C_BASE_CFG_BYTES + 2336; // 3524

    // C++ 结构：SSkillModelBufCfg = SSkillEffectlBaseCfg + 3780 bytes
    private static final int C_BUF_CFG_BYTES = C_BASE_CFG_BYTES + 3780; // 4968

    // C++ 结构：SSNewSkillCfg
    private static final int C_NEW_SKILL_FIXED_BYTES = 72;
    private static final int C_NEW_SKILL_CFG_BYTES = C_NEW_SKILL_FIXED_BYTES + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT); // 1224



    private EffectConfig parseSkillModelAccountCfg(ByteString raw) {


        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_ACCOUNT_CFG_BYTES) {
            // C++ 是直接 memcpy(struct)；长度不对基本意味着结构布局不一致。
            log.warn("SkillModelAccountCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_ACCOUNT_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        // ---- SSkillEffectlBaseCfg ----
        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        // asSkillModelList: offset=36（对齐 C++ SSkillEffectlBaseCfg.asSkillModelList[] -> SSNextSkillEffectCfg）

        List<Integer> hitNext = new ArrayList<>();
        List<EffectConfig.NextEffectCfg> hitNextCfgs = new ArrayList<>();

        int nextBase = C_BASE_FIXED_BYTES;
        for (int i = 0; i < C_MAX_NEXT; i++) {
            int off = nextBase + i * C_NEXT_EFFECT_CFG_BYTES;
            int nextEffectId = buf.getInt(off);
            int delayMs = buf.getInt(off + 4);

            // n32DependedArr[16]
            List<Integer> dependedArr = new ArrayList<>();
            int dependBase = off + 8;
            for (int j = 0; j < C_MAX_DEPEND; j++) {
                int depId = buf.getInt(dependBase + j * 4);
                if (depId > 0) {
                    dependedArr.add(depId);
                }
            }

            if (nextEffectId > 0) {
                hitNext.add(nextEffectId);
                hitNextCfgs.add(new EffectConfig.NextEffectCfg(nextEffectId, delayMs, dependedArr));
            }
        }


        // ---- SEffectInfo ----
        int effectInfoBase = C_BASE_CFG_BYTES;
        int effectCate = buf.getInt(effectInfoBase);
        int baseValue = buf.getInt(effectInfoBase + 4);

        int addCateBase = effectInfoBase + 12;
        int addValBase = addCateBase + (4 * C_MAX_CACU);
        int multCateBase = addValBase + (4 * C_MAX_CACU);
        int multValBase = multCateBase + (4 * C_MAX_CACU);

        // 对齐 C++：SEffectInfo.bIfBlastAttack + n32BlastAttPercent/n32BlastAttRate
        int blastFlagOff = multValBase + (4 * C_MAX_CACU); // 268
        boolean ifBlastAttack = bytes[blastFlagOff] != 0;
        int blastAttPercent = buf.getInt(blastFlagOff + 4);
        int blastAttRate = buf.getInt(blastFlagOff + 8);


        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelAccount#" + effectId);
        cfg.setBaseValue(baseValue);

        applyBaseEffectCfg(base, cfg);


        // 对齐 C++：Account 模块的 effect cate 决定伤害/治疗/属性改变。
        applyEffectCateToConfig(effectCate, cfg);

        // 对齐 C++：暴击配置（仅对“技能效果自身的暴击”生效；普攻会额外叠加基础暴击属性）
        cfg.setBlastRatePermille(blastAttPercent);
        cfg.setBlastDamageRatePermille(blastAttRate);
        cfg.setCanCrit(ifBlastAttack || blastAttPercent > 0);


        // 加算（Add Cacu）
        for (int i = 0; i < C_MAX_CACU; i++) {
            int cateCode = buf.getInt(addCateBase + i * 4);
            int permille = buf.getInt(addValBase + i * 4);
            EffectConfig.EffectCaculateCate cate = EffectConfig.EffectCaculateCate.fromCode(cateCode);
            if (cate == EffectConfig.EffectCaculateCate.NONE) {
                continue;
            }
            if (permille == 0) {
                continue;
            }
            cfg.addAdditiveCaculateModifier(cate, permille);
        }

        // 乘算（Mult Cacu）
        for (int i = 0; i < C_MAX_CACU; i++) {
            int cateCode = buf.getInt(multCateBase + i * 4);
            int permille = buf.getInt(multValBase + i * 4);
            EffectConfig.EffectCaculateCate cate = EffectConfig.EffectCaculateCate.fromCode(cateCode);
            if (cate == EffectConfig.EffectCaculateCate.NONE) {
                continue;
            }
            if (permille == 0) {
                continue;
            }
            cfg.addMultiplicativeCaculateModifier(cate, permille);
        }

        if (!hitNext.isEmpty()) {
            cfg.setHitNextEffectIds(hitNext);
        }
        if (hitNextCfgs != null && !hitNextCfgs.isEmpty()) {
            cfg.setHitNextEffects(hitNextCfgs);
        }

        return cfg;

    }

    private EffectConfig parseSkillModelMoveCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_MOVE_CFG_BYTES) {
            log.warn("SkillModelMoveCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_MOVE_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        // ---- SSkillEffectlBaseCfg ----
        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        // asSkillModelList: offset=36（Move 的“结束链”，对齐 C++ MoveEffect 正常结束时触发）


        List<Integer> endNext = new ArrayList<>();
        List<EffectConfig.NextEffectCfg> endNextCfgs = new ArrayList<>();

        int nextBase = C_BASE_FIXED_BYTES;
        for (int i = 0; i < C_MAX_NEXT; i++) {
            int off = nextBase + i * C_NEXT_EFFECT_CFG_BYTES;
            int nextEffectId = buf.getInt(off);
            int delayMs = buf.getInt(off + 4);

            List<Integer> dependedArr = new ArrayList<>();
            int dependBase = off + 8;
            for (int j = 0; j < C_MAX_DEPEND; j++) {
                int depId = buf.getInt(dependBase + j * 4);
                if (depId > 0) {
                    dependedArr.add(depId);
                }
            }

            if (nextEffectId > 0) {
                endNext.add(nextEffectId);
                endNextCfgs.add(new EffectConfig.NextEffectCfg(nextEffectId, delayMs, dependedArr));
            }
        }

        // ---- SSkillModelMoveCfg 额外字段 ----
        int moveBase = C_BASE_CFG_BYTES;
        int useMp = buf.getInt(moveBase);
        int useHp = buf.getInt(moveBase + 4);
        int useCp = buf.getInt(moveBase + 8);
        int moveType = buf.getInt(moveBase + 12);
        int movedTargetType = buf.getInt(moveBase + 16);
        int moveToTargetType = buf.getInt(moveBase + 20);
        int angleDeg = buf.getInt(moveBase + 24);
        int distance = buf.getInt(moveBase + 28);
        int speed = buf.getInt(moveBase + 32);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelMove#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.MOVE);

        applyBaseEffectCfg(base, cfg);


        cfg.setMoveUseMp(useMp);
        cfg.setMoveUseHp(useHp);
        cfg.setMoveUseCp(useCp);
        cfg.setMoveType(moveType);
        cfg.setMovedTargetType(movedTargetType);
        cfg.setMoveToTargetType(moveToTargetType);
        cfg.setMoveAngleDeg(angleDeg);
        cfg.setMoveDistance(distance);
        cfg.setMoveSpeed(speed);

        if (!endNext.isEmpty()) {
            cfg.setEndNextEffectIds(endNext);
        }
        if (endNextCfgs != null && !endNextCfgs.isEmpty()) {
            cfg.setEndNextEffects(endNextCfgs);
        }

        return cfg;
    }

    private static final class NextListParsed {
        private final List<Integer> ids;
        private final List<EffectConfig.NextEffectCfg> cfgs;

        private NextListParsed(List<Integer> ids, List<EffectConfig.NextEffectCfg> cfgs) {
            this.ids = ids;
            this.cfgs = cfgs;
        }
    }

    private static NextListParsed parseNextList(ByteBuffer buf, int nextBaseOffset) {
        List<Integer> ids = new ArrayList<>();
        List<EffectConfig.NextEffectCfg> cfgs = new ArrayList<>();

        for (int i = 0; i < C_MAX_NEXT; i++) {
            int off = nextBaseOffset + i * C_NEXT_EFFECT_CFG_BYTES;
            int nextEffectId = buf.getInt(off);
            int delayMs = buf.getInt(off + 4);

            List<Integer> dependedArr = new ArrayList<>();
            int dependBase = off + 8;
            for (int j = 0; j < C_MAX_DEPEND; j++) {
                int depId = buf.getInt(dependBase + j * 4);
                if (depId > 0) {
                    dependedArr.add(depId);
                }
            }

            if (nextEffectId > 0) {
                ids.add(nextEffectId);
                cfgs.add(new EffectConfig.NextEffectCfg(nextEffectId, delayMs, dependedArr));
            }
        }

        return new NextListParsed(ids, cfgs);
    }

    /** SNextSkillEffectCfg[] → 后续效果链（字段名即契约） */
    private static NextListParsed parseNextList(SNextSkillEffectCfg[] list) {
        List<Integer> ids = new ArrayList<>();
        List<EffectConfig.NextEffectCfg> cfgs = new ArrayList<>();
        if (list == null) {
            return new NextListParsed(ids, cfgs);
        }

        for (SNextSkillEffectCfg next : list) {
            if (next == null) {
                continue;
            }
            List<Integer> dependedArr = new ArrayList<>();
            for (int depId : next.dependedArr) {
                if (depId > 0) {
                    dependedArr.add(depId);
                }
            }
            if (next.skillEffectID > 0) {
                ids.add(next.skillEffectID);
                cfgs.add(new EffectConfig.NextEffectCfg(next.skillEffectID, next.delay, dependedArr));
            }
        }

        return new NextListParsed(ids, cfgs);
    }

    private static final class BaseEffectCfgParsed {
        private final boolean cooldownEnabled;
        private final int triggerRatePermille;
        private final boolean affectBuilding;
        private final boolean affectHero;
        private final boolean affectMonster;
        private final int targetTypeCode;
        private final int releaseDelayMs;

        private BaseEffectCfgParsed(boolean cooldownEnabled,
                                    int triggerRatePermille,
                                    boolean affectBuilding,
                                    boolean affectHero,
                                    boolean affectMonster,
                                    int targetTypeCode,
                                    int releaseDelayMs) {
            this.cooldownEnabled = cooldownEnabled;
            this.triggerRatePermille = triggerRatePermille;
            this.affectBuilding = affectBuilding;
            this.affectHero = affectHero;
            this.affectMonster = affectMonster;
            this.targetTypeCode = targetTypeCode;
            this.releaseDelayMs = releaseDelayMs;
        }
    }

    private static BaseEffectCfgParsed parseBaseEffectCfg(ByteBuffer buf, byte[] bytes) {
        if (buf == null || bytes == null || bytes.length < C_BASE_FIXED_BYTES) {
            return new BaseEffectCfgParsed(false, 0, true, true, true, 2, 0);
        }
        boolean cooldownEnabled = bytes[8] != 0;
        int triggerRatePermille = buf.getInt(12);
        boolean affectBuilding = bytes[16] != 0;
        boolean affectHero = bytes[17] != 0;
        boolean affectMonster = bytes[18] != 0;
        int targetTypeCode = buf.getInt(24);
        int releaseDelayMs = buf.getInt(32);
        return new BaseEffectCfgParsed(
                cooldownEnabled,
                triggerRatePermille,
                affectBuilding,
                affectHero,
                affectMonster,
                targetTypeCode,
                releaseDelayMs
        );
    }

    private static EffectConfig.TargetType parseEffectTargetType(int targetTypeCode) {
        switch (targetTypeCode) {
            case 1:
                // 对齐 C++ `eSMTC_Self`：effect 级 camp 过滤实际表示“非敌方/同阵营”，不是严格 `caster==target`。
                return EffectConfig.TargetType.ALLY;
            case 3:
                return EffectConfig.TargetType.ALL;
            case 2:
            default:
                return EffectConfig.TargetType.ENEMY;
        }
    }

    private static void applyBaseEffectCfg(BaseEffectCfgParsed base, EffectConfig cfg) {
        if (cfg == null || base == null) {
            return;
        }

        cfg.setCooldownEnabled(base.cooldownEnabled);

        // 对齐 C++：触发概率为千分比（0 表示必触发）
        if (base.triggerRatePermille <= 0) {
            cfg.setTriggerChance(1.0f);
        } else {
            cfg.setTriggerChance(Math.max(0.0f, Math.min(1.0f, base.triggerRatePermille / 1000.0f)));
        }

        cfg.setAffectBuilding(base.affectBuilding);
        cfg.setAffectHero(base.affectHero);
        cfg.setAffectMonster(base.affectMonster);
        cfg.setTargetType(parseEffectTargetType(base.targetTypeCode));
        cfg.setTriggerDelay(Math.max(0, base.releaseDelayMs));
    }



    private EffectConfig parseSkillModelLeadingCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_LEADING_CFG_BYTES) {
            log.warn("SkillModelLeadingCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_LEADING_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        // Leading：成功结束触发 endModelList（复用 base.asSkillModelList）

        NextListParsed endNext = parseNextList(buf, C_BASE_FIXED_BYTES);


        int leadingTime = buf.getInt(C_BASE_CFG_BYTES);
        boolean checkTargetState = bytes[C_BASE_CFG_BYTES + 4] != 0;

        // 对齐 C++ SSkillEffectlBaseCfg：
        // 0:id，4:type，8:bIsCoolDown(+pad)，12:triggerRate，16/17/18:影响标记，
        // 19:bIsCanMove,20:bIsCanBreak,24:eTargetType,28:eBuffTarget,32:releaseDelay
        boolean canMove = bytes[19] != 0;
        boolean canBreak = bytes[20] != 0;

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelLeading#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.LEADING);
        cfg.setDuration(Math.max(0, leadingTime));
        cfg.setLeadingCheckTargetState(checkTargetState);
        cfg.setEffectCanMove(canMove);
        cfg.setEffectCanBreak(canBreak);

        applyBaseEffectCfg(base, cfg);


        if (endNext != null && endNext.ids != null && !endNext.ids.isEmpty()) {

            cfg.setEndNextEffectIds(endNext.ids);
        }
        if (endNext != null && endNext.cfgs != null && !endNext.cfgs.isEmpty()) {
            cfg.setEndNextEffects(endNext.cfgs);
        }

        return cfg;
    }

    private EffectConfig parseSkillModelEmitCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_EMIT_CFG_BYTES) {
            log.warn("SkillModelEmitCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_EMIT_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        // Emit：命中触发 hitModelList（复用 base.asSkillModelList）

        NextListParsed hitNext = parseNextList(buf, C_BASE_FIXED_BYTES);


        int emitBase = C_BASE_CFG_BYTES;
        int emitType = buf.getInt(emitBase + 12);
        int projSpeed = buf.getInt(emitBase + 16);
        int flyPar1 = buf.getInt(emitBase + 20);
        int flyPar2 = buf.getInt(emitBase + 24);
        int flyPar3 = buf.getInt(emitBase + 28);
        boolean penetrate = bytes[emitBase + 32] != 0;
        int projectileLifeTime = buf.getInt(emitBase + 36);
        int collideRadius = buf.getInt(emitBase + 40);
        int projectileNum = buf.getInt(emitBase + 44);
        int projectileAngle = buf.getInt(emitBase + 48);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelEmit#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.FLY);

        applyBaseEffectCfg(base, cfg);


        cfg.setProjectileSpeed(Math.max(0f, (float) projSpeed));

        cfg.setFlyPar3(flyPar3);
        cfg.setProjectilePenetrate(penetrate);
        cfg.setDuration(Math.max(0, projectileLifeTime));
        cfg.setProjectileCollideRadius(Math.max(0f, (float) collideRadius));
        cfg.setProjectileNum(Math.max(1, projectileNum));
        cfg.setProjectileAngleDeg(projectileAngle);

        // Bounce 语义：flyPar1/2
        cfg.setBounceMaxCount(Math.max(0, flyPar1));
        cfg.setBounceSearchRange(Math.max(0f, (float) flyPar2));

        // EmitType
        switch (emitType) {
            case 2:
                cfg.setFlyEmitType(EffectConfig.FlyEmitType.DIRECT);
                break;
            case 3:
                cfg.setFlyEmitType(EffectConfig.FlyEmitType.BOOMERANG);
                break;
            case 4:
                cfg.setFlyEmitType(EffectConfig.FlyEmitType.BOUNCE);
                break;
            case 5:
                cfg.setFlyEmitType(EffectConfig.FlyEmitType.BOUNCE_NO_REPEAT);
                break;
            case 6:
                cfg.setFlyEmitType(EffectConfig.FlyEmitType.AREA);
                break;
            case 7:
                cfg.setFlyEmitType(EffectConfig.FlyEmitType.AUTO_FIND);
                break;
            case 1:
            default:
                cfg.setFlyEmitType(EffectConfig.FlyEmitType.FOLLOW);
                break;
        }

        if (hitNext != null && hitNext.ids != null && !hitNext.ids.isEmpty()) {
            cfg.setHitNextEffectIds(hitNext.ids);
        }
        if (hitNext != null && hitNext.cfgs != null && !hitNext.cfgs.isEmpty()) {
            cfg.setHitNextEffects(hitNext.cfgs);
        }

        return cfg;
    }

    private EffectConfig parseSkillModelRangeCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_RANGE_CFG_BYTES) {
            log.warn("SkillModelRangeCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_RANGE_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        // Range：按 interval 命中触发 intervalModelList（复用 base.asSkillModelList）

        NextListParsed intervalNext = parseNextList(buf, C_BASE_FIXED_BYTES);


        int rangeBase = C_BASE_CFG_BYTES;
        int aoeCate = buf.getInt(rangeBase + 12);
        int rangeInterval = buf.getInt(rangeBase + 16);
        int rangeTimes = buf.getInt(rangeBase + 20);
        int shapeType = buf.getInt(rangeBase + 24);
        int rangePar1 = buf.getInt(rangeBase + 28);
        int rangePar2 = buf.getInt(rangeBase + 32);
        int maxEffectObj = buf.getInt(rangeBase + 36);
        int lifeTime = buf.getInt(rangeBase + 40);
        int releaseDist = buf.getInt(rangeBase + 76);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelRange#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.RANGE);

        applyBaseEffectCfg(base, cfg);


        // AOE 中心

        switch (aoeCate) {
            case 2:
                cfg.setSkillAoeCate(EffectConfig.SkillAOECate.TARGET_CENTER);
                break;
            case 3:
                cfg.setSkillAoeCate(EffectConfig.SkillAOECate.FIX_DIST_EX);
                break;
            case 1:
            default:
                cfg.setSkillAoeCate(EffectConfig.SkillAOECate.SELF_CENTER);
                break;
        }

        // 形状
        switch (shapeType) {
            case 2:
                cfg.setRangeShapeType(EffectConfig.RangeShapeType.RECTANGLE);
                break;
            case 3:
                cfg.setRangeShapeType(EffectConfig.RangeShapeType.SECTOR);
                break;
            case 1:
                cfg.setRangeShapeType(EffectConfig.RangeShapeType.CIRCLE);
                break;
            default:
                cfg.setRangeShapeType(null);
                break;
        }

        cfg.setRangePar1((float) rangePar1);
        cfg.setRangePar2((float) rangePar2);
        cfg.setMaxTargets(maxEffectObj > 0 ? maxEffectObj : cfg.getMaxTargets());
        cfg.setDuration(Math.max(0, lifeTime));
        cfg.setIntervalTime(Math.max(0, rangeInterval));
        cfg.setReleaseDist((float) releaseDist);
        cfg.setRangeTimes(rangeTimes);

        // 对齐 C++：bIfHasEffect 控制 Range 是否作为“有表现的场域效果”对外同步。
        boolean hasEffect = false;
        int flagOff = rangeBase + 80;
        if (flagOff >= 0 && flagOff < bytes.length) {
            hasEffect = bytes[flagOff] != 0;
        }
        cfg.setRangeHasEffect(hasEffect);

        if (intervalNext != null && intervalNext.ids != null && !intervalNext.ids.isEmpty()) {
            cfg.setIntervalNextEffectIds(intervalNext.ids);
        }
        if (intervalNext != null && intervalNext.cfgs != null && !intervalNext.cfgs.isEmpty()) {
            cfg.setIntervalNextEffects(intervalNext.cfgs);
        }

        return cfg;
    }

    private EffectConfig parseSkillModelSummonCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_SUMMON_CFG_BYTES) {
            log.warn("SkillModelSummonCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_SUMMON_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        int summonBase = C_BASE_CFG_BYTES;



        int summonType = buf.getInt(summonBase + 12);
        int summonWayType = buf.getInt(summonBase + 16);

        List<Integer> npcIds = new ArrayList<>();
        List<Integer> npcNums = new ArrayList<>();

        int totalNum = 0;
        for (int i = 0; i < 5; i++) {
            int npcId = buf.getInt(summonBase + 20 + i * 4);
            int n = buf.getInt(summonBase + 40 + i * 4);
            if (npcId > 0 && n > 0) {
                npcIds.add(npcId);
                npcNums.add(n);
                totalNum += n;
            }
        }

        int distance = buf.getInt(summonBase + 60);
        int lifeTime = buf.getInt(summonBase + 64);

        // 兼容旧实现：仍保留 baseValue/maxTargets 的粗粒度映射
        int npcId0 = !npcIds.isEmpty() ? npcIds.get(0) : buf.getInt(summonBase + 20);


        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelSummon#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.SUMMON);

        applyBaseEffectCfg(base, cfg);



        cfg.setBaseValue(Math.max(1, npcId0));
        cfg.setMaxTargets(Math.max(1, totalNum));
        cfg.setDuration(Math.max(0, lifeTime));

        // 对齐 C++ SSkillModuleSummonCfg：type/way/npcIds/nums/distance
        cfg.setSummonType(summonType);
        cfg.setSummonWayType(summonWayType);
        cfg.setSummonNpcTypeIds(npcIds);
        cfg.setSummonNums(npcNums);
        cfg.setSummonDistance(distance);

        return cfg;

    }

    private EffectConfig parseSkillModelSwitchCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_SWITCH_CFG_BYTES) {
            log.warn("SkillModelSwitchCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_SWITCH_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed baseCfg = parseBaseEffectCfg(buf, bytes);

        int base = C_BASE_CFG_BYTES;


        List<Integer> passiveIds = new ArrayList<>();
        int arrBase = base + 12;
        for (int i = 0; i < C_MAX_NEXT; i++) {
            int pid = buf.getInt(arrBase + i * 4);
            if (pid > 0) {
                passiveIds.add(pid);
            }
        }

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelSwitch#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.SWITCH);

        applyBaseEffectCfg(baseCfg, cfg);


        cfg.setSwitchPassiveSkillIds(passiveIds);


        return cfg;
    }

    private EffectConfig parseSkillModelPurificationCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_PURIFICATION_CFG_BYTES) {
            log.warn("SkillModelPurificationCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_PURIFICATION_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        int purBase = C_BASE_CFG_BYTES;


        int purType = buf.getInt(purBase + 12);

        List<Integer> purParams = new ArrayList<>();
        int paramBase = purBase + 16;
        for (int i = 0; i < C_MAX_NEXT; i++) {
            int p = buf.getInt(paramBase + i * 4);
            if (p != 0) {
                purParams.add(p);
            }
        }

        int maxNum = buf.getInt(purBase + 80);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelPurify#" + effectId + "#type" + purType);
        cfg.setEffectType(EffectConfig.EffectType.PURIFY);

        applyBaseEffectCfg(base, cfg);


        // 对齐 C++ SSkillModelPurificationCfg：ePurType + lPurParameters[] + n32MaxNum

        cfg.setPurificationType(EffectConfig.PurificationType.fromCode(purType));
        cfg.setPurificationParameters(purParams);
        cfg.setPurificationMaxNum(Math.max(0, maxNum));

        return cfg;
    }

    private EffectConfig parseSkillModelLinkCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_LINK_CFG_BYTES) {
            log.warn("SkillModelLinkCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_LINK_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        int linkBase = C_BASE_CFG_BYTES;

        boolean canBeBreak = bytes[linkBase + 12] != 0;

        int startPointType = buf.getInt(linkBase + 16);
        int farthestDistance = buf.getInt(linkBase + 24);
        int lastTime = buf.getInt(linkBase + 28);

        int breakListOff = linkBase + 32;
        int finishListOff = breakListOff + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT);

        NextListParsed breakNext = parseNextList(buf, breakListOff);
        NextListParsed finishNext = parseNextList(buf, finishListOff);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelLink#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.LINK);

        applyBaseEffectCfg(base, cfg);


        cfg.setLinkCanBeBreak(canBeBreak);

        cfg.setLinkUseCasterPosAsStartPoint(startPointType == 1);
        cfg.setRange(Math.max(0f, (float) farthestDistance));
        cfg.setDuration(Math.max(0, lastTime));

        if (breakNext != null && breakNext.ids != null && !breakNext.ids.isEmpty()) {
            cfg.setLinkBreakNextEffectIds(breakNext.ids);
        }
        if (breakNext != null && breakNext.cfgs != null && !breakNext.cfgs.isEmpty()) {
            cfg.setLinkBreakNextEffects(breakNext.cfgs);
        }

        if (finishNext != null && finishNext.ids != null && !finishNext.ids.isEmpty()) {
            cfg.setLinkFinishNextEffectIds(finishNext.ids);
        }
        if (finishNext != null && finishNext.cfgs != null && !finishNext.cfgs.isEmpty()) {
            cfg.setLinkFinishNextEffects(finishNext.cfgs);
        }

        return cfg;
    }

    private EffectConfig parseSkillModelBufCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_BUF_CFG_BYTES) {
            log.warn("SkillModelBufCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_BUF_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = buf.getInt(0);
        if (effectId <= 0) {
            return null;
        }

        BaseEffectCfgParsed base = parseBaseEffectCfg(buf, bytes);

        int bbase = C_BASE_CFG_BYTES;



        int buffType = buf.getInt(bbase + 12);
        int lastTick = buf.getInt(bbase + 16);
        int interval = buf.getInt(bbase + 20);
        int replaceType = buf.getInt(bbase + 24);
        int replaceTimes = buf.getInt(bbase + 28);
        int rejectId = buf.getInt(bbase + 32);
        int replaceId = buf.getInt(bbase + 36);
        boolean clearAtDie = buf.get(bbase + 40) != 0;

        int startListOff = bbase + 44;
        int intervalListOff = startListOff + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT);
        int endListOff = intervalListOff + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT);

        NextListParsed startNext = parseNextList(buf, startListOff);
        NextListParsed intervalNext = parseNextList(buf, intervalListOff);
        NextListParsed endNext = parseNextList(buf, endListOff);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelBuff#" + effectId);

        // eBuffType：0=other，1=positive，2=negative
        if (buffType == 2) {
            cfg.setEffectType(EffectConfig.EffectType.DEBUFF);
        } else {
            cfg.setEffectType(EffectConfig.EffectType.BUFF);
        }

        applyBaseEffectCfg(base, cfg);



        cfg.setDuration(Math.max(0, lastTick));
        cfg.setIntervalTime(Math.max(0, interval));

        // ReplaceType 映射（对齐 C++ EReplaceType）
        switch (replaceType) {
            case 1:
                cfg.setReplaceType(EffectConfig.ReplaceType.FORBID);
                break;
            case 2:
                cfg.setReplaceType(EffectConfig.ReplaceType.RESET);
                break;
            case 3:
                cfg.setReplaceType(EffectConfig.ReplaceType.SINGLE_CALCULATE);
                break;
            default:
                cfg.setReplaceType(EffectConfig.ReplaceType.NONE);
                break;
        }

        cfg.setReplaceTimes(Math.max(0, replaceTimes));
        cfg.setRejectId(Math.max(0, rejectId));
        cfg.setReplaceId(Math.max(0, replaceId));
        cfg.setClearAtDie(clearAtDie);

        if (startNext != null && startNext.ids != null && !startNext.ids.isEmpty()) {
            cfg.setStartNextEffectIds(startNext.ids);
        }
        if (startNext != null && startNext.cfgs != null && !startNext.cfgs.isEmpty()) {
            cfg.setStartNextEffects(startNext.cfgs);
        }

        if (intervalNext != null && intervalNext.ids != null && !intervalNext.ids.isEmpty()) {
            cfg.setIntervalNextEffectIds(intervalNext.ids);
        }
        if (intervalNext != null && intervalNext.cfgs != null && !intervalNext.cfgs.isEmpty()) {
            cfg.setIntervalNextEffects(intervalNext.cfgs);
        }

        if (endNext != null && endNext.ids != null && !endNext.ids.isEmpty()) {
            cfg.setEndNextEffectIds(endNext.ids);
        }
        if (endNext != null && endNext.cfgs != null && !endNext.cfgs.isEmpty()) {
            cfg.setEndNextEffects(endNext.cfgs);
        }

        // ---- SEffectInfo ----
        // 对齐 C++ SSkillModelBufCfg::sEffectInfo（用于 Purify(byEffect) 等按 EffectCate 策略）。
        int effectInfoBase = endListOff + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT);
        int effectCate = buf.getInt(effectInfoBase);
        int baseValue = buf.getInt(effectInfoBase + 4);
        cfg.setEffectCateCode(effectCate);
        cfg.setBaseValue(baseValue);

        return cfg;
    }

    private static void applyEffectCateToConfig(int effectCate, EffectConfig cfg) {


        // 对齐 C++ enum EEffectCate（见 FBAll_Const.h）
        switch (effectCate) {
            case 1: // eEffectCate_PhyHurt
                cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
                cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
                break;
            case 2: // eEffectCate_MagicHurt
                cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
                cfg.setDamageType(EffectConfig.DamageType.MAGIC);
                break;
            case 29: // eEffectCate_TrueHurt
                cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
                cfg.setDamageType(EffectConfig.DamageType.TRUE);
                break;
            case 3: // eEffectCate_CurHP
                cfg.setEffectType(EffectConfig.EffectType.HEAL);
                break;
            default:
                // 其他类型（属性改变/控制等）在 Java 侧后续再细化；先落到 BUFF，保证链式展开不 NPE。
                cfg.setEffectType(EffectConfig.EffectType.BUFF);
                break;
        }
    }


    private void indexEffectConfigs(SkillConfig skillConfig) {

        if (skillConfig == null) {
            return;
        }

        indexEffectConfigList(skillConfig.getEffects());
        indexEffectConfigList(skillConfig.getIntervalEffects());
    }

    private void indexEffectConfigList(List<EffectConfig> list) {
        if (list == null || list.isEmpty()) {
            return;
        }

        for (EffectConfig ec : list) {
            if (ec == null) {
                continue;
            }
            int id = ec.getEffectId();
            if (id <= 0) {
                continue;
            }
            effectConfigs.put(id, ec);
        }
    }
    
    /**
     * 检查技能是否存在
     */
    public boolean hasSkill(int skillId) {
        return skillConfigs.containsKey(skillId);
    }
    
    /**
     * 获取技能数量
     */
    public int getSkillCount() {
        return skillConfigs.size();
    }
    
    /**
     * 重新加载配置
     */
    public void reload() {
        skillConfigs.clear();
        effectConfigs.clear();
        skillsByType.clear();
        initializeDefaultConfigs();
        log.info("Reloaded skill configs");
    }
    
    /**
     * 从文件加载配置（预留接口）
     */
    public void loadFromFile(String configPath) {
        // TODO: 实现从配置文件加载技能配置
        log.info("Loading skill configs from file: path={}", configPath);
    }
    
    /**
     * 保存配置到文件（预留接口）
     */
    public void saveToFile(String configPath) {
        // TODO: 实现保存技能配置到文件
        log.info("Saving skill configs to file: path={}", configPath);
    }
}