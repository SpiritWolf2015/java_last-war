package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.skill.SkillType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
public class SkillConfigManager {
    
    private static final Logger log = LoggerFactory.getLogger(SkillConfigManager.class);
    
    // 单例实例
    private static volatile SkillConfigManager instance;
    
    // 技能配置缓存
    private final Map<Integer, SkillConfig> skillConfigs = new ConcurrentHashMap<>();

    /**
     * effectId -> EffectConfig 索引（对齐 C++ 侧“通过 effectId 创建效果/展开链”的使用方式）。
     */
    private final Map<Integer, EffectConfig> effectConfigs = new ConcurrentHashMap<>();
    
    // 按类型分组的技能配置
    private final Map<SkillType, List<SkillConfig>> skillsByType = new ConcurrentHashMap<>();
    
    private SkillConfigManager() {
        initializeDefaultConfigs();
    }
    
    /**
     * 获取单例实例
     */
    public static SkillConfigManager getInstance() {
        if (instance == null) {
            synchronized (SkillConfigManager.class) {
                if (instance == null) {
                    instance = new SkillConfigManager();
                }
            }
        }
        return instance;
    }
    
    /**
     * 初始化默认配置
     */
    private void initializeDefaultConfigs() {
        // 创建一些示例技能配置
        createDefaultSkillConfigs();
        log.info("技能配置管理器初始化完成，加载了 {} 个技能配置", skillConfigs.size());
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
        magicDamage.setCanCrit(true);
        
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
        
        // 按类型分组
        SkillType type = config.getSkillType();
        skillsByType.computeIfAbsent(type, k -> new ArrayList<>()).add(config);
        
        log.debug("添加技能配置: {} (ID: {})", config.getSkillName(), config.getSkillId());
    }
    
    /**
     * 获取技能配置
     */
    public SkillConfig getSkillConfig(int skillId) {
        return skillConfigs.get(skillId);
    }
    
    /**
     * 获取指定类型的所有技能配置
     */
    public List<SkillConfig> getSkillsByType(SkillType type) {
        return skillsByType.getOrDefault(type, new ArrayList<>());
    }
    
    /**
     * 获取所有技能配置
     */
    public Map<Integer, SkillConfig> getAllSkillConfigs() {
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
        log.info("技能配置已重新加载");
    }
    
    /**
     * 从文件加载配置（预留接口）
     */
    public void loadFromFile(String configPath) {
        // TODO: 实现从配置文件加载技能配置
        log.info("从文件加载技能配置: {}", configPath);
    }
    
    /**
     * 保存配置到文件（预留接口）
     */
    public void saveToFile(String configPath) {
        // TODO: 实现保存技能配置到文件
        log.info("保存技能配置到文件: {}", configPath);
    }
}