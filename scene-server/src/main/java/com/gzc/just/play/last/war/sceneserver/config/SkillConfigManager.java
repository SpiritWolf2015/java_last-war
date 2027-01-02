package com.gzc.just.play.last.war.sceneserver.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadFormatException;
import com.gzc.just.play.last.war.common.config.cs.SEffectInfo;
import com.gzc.just.play.last.war.common.config.cs.SNextSkillEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBaseCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBufCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelEmitCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLeadingCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLinkCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelMoveCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelPurificationCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelRangeCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelSwitchCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModuleSummonCfg;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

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
@Singleton
public class SkillConfigManager implements ProcessDao, SkillConfigLookup {

    /** 技能类型查找服务，由编译期图注入。 */
    private final SkillTypeService skillTypeService;

    /** 纯函数服务，由编译期图注入。 */
    private final BattleUnitImpactService battleUnitImpactService;

    /** 阵营关系判定服务，由编译期图注入。 */
    private final CampRelationService campRelationService;

    /** 配置 payload 编解码器（CS 与 SS 共用，见 ConfigPayloadCodec） */
    ConfigPayloadCodec codec;

    private static final Logger LOGGER = LoggerFactory.getLogger(SkillConfigManager.class);

    // 技能配置缓存
    private Map<Integer, SkillConfig> skillConfigs = new HashMap<>();

    /**
     * effectId -> EffectConfig 索引（对齐 C++ 侧“通过 effectId 创建效果/展开链”的使用方式）。
     */
    private Map<Integer, EffectConfig> effectConfigs = new HashMap<>();

    // 按类型分组的技能配置
    private Map<SkillType, List<SkillConfig>> skillsByType = new HashMap<>();

    @Inject
    public SkillConfigManager(CampRelationService campRelationService,
        BattleUnitImpactService battleUnitImpactService, SkillTypeService skillTypeService) {
        this.skillTypeService = skillTypeService;
        this.battleUnitImpactService = battleUnitImpactService;
        this.campRelationService = campRelationService;
        initializeDefaultConfigs();
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    /** 装配期注入配置载荷编解码器（dao 具名入口）。 */
    void configureCodec(ConfigPayloadCodec codec) {
        this.codec = codec;
    }

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public SkillConfigManager() {
        this.skillTypeService = null;
        this.battleUnitImpactService = null;
        this.campRelationService = null;
    }

    /**
     * 初始化默认配置
     */
    private void initializeDefaultConfigs() {
        // 创建一些示例技能配置
        createDefaultSkillConfigs();
        LOGGER.info("Initialized SkillConfigManager: loaded {} skill configs", skillConfigs.size());
    }

    /**
     * 创建默认技能配置
     */
    private void createDefaultSkillConfigs() {
        // 1. 普通攻击
        SkillConfig normalAttack = new SkillConfig(1001, "普通攻击", campRelationService,
            battleUnitImpactService, skillTypeService);
        normalAttack.setSkillType(SkillType.NORMAL_ATTACK);
        normalAttack.setPrepareDuration(200);
        normalAttack.setReleaseDuration(100);
        normalAttack.setCooldownTime(1000);
        normalAttack.setCastRange(150);
        normalAttack.setManaCost(0);
        normalAttack.setCanTargetEnemy(true);
        normalAttack.setRequiresTarget(true);

        // 添加伤害效果
        EffectConfig damageEffect = new EffectConfig(campRelationService, battleUnitImpactService);
        damageEffect.setEffectId(10011);
        damageEffect.setEffectType(EffectType.DAMAGE);
        damageEffect.setEffectName("普通攻击伤害");
        damageEffect.setDamageType(EffectDamageType.PHYSICAL);
        damageEffect.setBaseValue(100);
        damageEffect.setCanCrit(true);
        damageEffect.setBlastRatePermille(0);
        damageEffect.setBlastDamageRatePermille(0);
        damageEffect.setCanDodge(true);

        // 添加物理攻击力加成
        EffectAttributeModifier attackModifier = new EffectAttributeModifier(
            EffectAttributeType.PHYSICAL_ATTACK, 1.0f, false);
        damageEffect.addAdditiveModifier(attackModifier);

        normalAttack.addEffect(damageEffect);
        addSkillConfig(normalAttack);

        // 2. 火球术
        SkillConfig fireball = new SkillConfig(2001, "火球术", campRelationService,
            battleUnitImpactService, skillTypeService);
        fireball.setSkillType(SkillType.SINGLE_TARGET);
        fireball.setPrepareDuration(800);
        fireball.setReleaseDuration(200);
        fireball.setCooldownTime(3000);
        fireball.setCastRange(400);
        fireball.setManaCost(50);
        fireball.setCanTargetEnemy(true);
        fireball.setRequiresTarget(true);

        // 添加魔法伤害效果
        EffectConfig magicDamage = new EffectConfig(campRelationService, battleUnitImpactService);
        magicDamage.setEffectId(20011);
        magicDamage.setEffectType(EffectType.DAMAGE);
        magicDamage.setEffectName("火球伤害");
        magicDamage.setDamageType(EffectDamageType.MAGIC);
        magicDamage.setBaseValue(200);
        // 对齐 C++：技能暴击依赖 effect 自身配置（blastRate/blastDamage）。
        magicDamage.setCanCrit(true);
        magicDamage.setBlastRatePermille(200);          // 20%（示例值）
        magicDamage.setBlastDamageRatePermille(0);      // 基准 2.0 倍

        // 添加魔法攻击力加成
        EffectAttributeModifier magicModifier = new EffectAttributeModifier(
            EffectAttributeType.MAGIC_ATTACK, 1.5f, false);
        magicDamage.addAdditiveModifier(magicModifier);

        // 命中后追加 DOT（演示 AddEffectsFromCfg 链式展开的最小闭环）
        EffectConfig burnDot = new EffectConfig(campRelationService, battleUnitImpactService);
        burnDot.setEffectId(20012);
        burnDot.setEffectType(EffectType.DAMAGE);
        burnDot.setEffectCategory(EffectCategory.OVER_TIME);
        burnDot.setEffectName("火球灼烧(DOT)");
        burnDot.setDamageType(EffectDamageType.MAGIC);
        burnDot.setDuration(3000);
        burnDot.setIntervalTime(1000);
        burnDot.setBaseValue(50);
        burnDot.setCanCrit(false);

        registerEffectConfig(burnDot);

        magicDamage.addHitNextEffectId(20012);

        fireball.addEffect(magicDamage);
        addSkillConfig(fireball);

        // 3. 治疗术
        SkillConfig heal = new SkillConfig(3001, "治疗术", campRelationService, battleUnitImpactService, skillTypeService);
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
        EffectConfig healEffect = new EffectConfig(campRelationService, battleUnitImpactService);
        healEffect.setEffectId(30011);
        healEffect.setEffectType(EffectType.HEAL);
        healEffect.setEffectName("治疗");
        healEffect.setBaseValue(150);

        // 添加魔法攻击力加成
        EffectAttributeModifier healModifier = new EffectAttributeModifier(
            EffectAttributeType.MAGIC_ATTACK, 0.8f, false);
        healEffect.addAdditiveModifier(healModifier);

        heal.addEffect(healEffect);
        addSkillConfig(heal);

        // 4. 火焰风暴（AOE技能）
        SkillConfig flameStorm = new SkillConfig(4001, "火焰风暴", campRelationService,
            battleUnitImpactService, skillTypeService);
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
        EffectConfig initialDamage = new EffectConfig(campRelationService, battleUnitImpactService);
        initialDamage.setEffectId(40011);
        initialDamage.setEffectType(EffectType.DAMAGE);
        initialDamage.setEffectCategory(EffectCategory.DIRECT);
        initialDamage.setEffectName("火焰风暴初始伤害");
        initialDamage.setDamageType(EffectDamageType.MAGIC);
        initialDamage.setBaseValue(300);
        initialDamage.setCanCrit(false);

        EffectAttributeModifier initialModifier = new EffectAttributeModifier(
            EffectAttributeType.MAGIC_ATTACK, 2.0f, false);
        initialDamage.addAdditiveModifier(initialModifier);

        flameStorm.addEffect(initialDamage);

        // 持续伤害（间隔效果）
        EffectConfig dotDamage = new EffectConfig(campRelationService, battleUnitImpactService);
        dotDamage.setEffectId(40012);
        dotDamage.setEffectType(EffectType.DAMAGE);
        dotDamage.setEffectCategory(EffectCategory.OVER_TIME);
        dotDamage.setEffectName("火焰风暴持续伤害");
        dotDamage.setDamageType(EffectDamageType.MAGIC);
        dotDamage.setBaseValue(100);
        dotDamage.setCanCrit(false);

        EffectAttributeModifier dotModifier = new EffectAttributeModifier(
            EffectAttributeType.MAGIC_ATTACK, 0.5f, false);
        dotDamage.addAdditiveModifier(dotModifier);

        flameStorm.addIntervalEffect(dotDamage);
        addSkillConfig(flameStorm);

        // 5. 力量祝福（Buff技能）
        SkillConfig strengthBless = new SkillConfig(5001, "力量祝福", campRelationService,
            battleUnitImpactService, skillTypeService);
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
        EffectConfig buffEffect = new EffectConfig(campRelationService, battleUnitImpactService);
        buffEffect.setEffectId(50011);
        buffEffect.setEffectType(EffectType.BUFF);
        buffEffect.setEffectName("力量祝福");
        buffEffect.setDuration(30000); // 30秒
        buffEffect.setBuffType(BuffType.ATTACK_BOOST);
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
        Map<Integer, SkillConfig> nextSkills = new HashMap<>(skillConfigs);
        Map<SkillType, List<SkillConfig>> nextByType = new HashMap<>();
        for (var entry : skillsByType.entrySet()) {
            nextByType.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);
        addSkillConfigTo(config, nextSkills, nextByType, nextEffects);
        skillConfigs = nextSkills;
        skillsByType = nextByType;
        effectConfigs = nextEffects;
    }

    /** 把技能配置写入本批局部快照，索引与日志键与公开注册入口逐字一致。 */
    private void addSkillConfigTo(SkillConfig config, Map<Integer, SkillConfig> skills,
        Map<SkillType, List<SkillConfig>> byType, Map<Integer, EffectConfig> effects) {
        skills.put(config.getSkillId(), config);

        // 建立 effectId -> EffectConfig 索引（用于 AddEffectsFromCfg）。
        indexEffectConfigsTo(config, effects);

        // 按类型分组；若同 skillId 被重新加载，先移除旧索引，避免重复。
        for (List<SkillConfig> configs : byType.values()) {
            java.util.Iterator<SkillConfig> iterator = configs.iterator();
            while (iterator.hasNext()) {
                SkillConfig existing = iterator.next();
                if (existing != null && existing.getSkillId() == config.getSkillId()) {
                    iterator.remove();
                }
            }
        }
        SkillType type = config.getSkillType();
        List<SkillConfig> bucket = byType.get(type);
        if (bucket == null) {
            bucket = new ArrayList<>();
            byType.put(type, bucket);
        }
        bucket.add(config);

        LOGGER.debug("Added skill config: name={}, skillId={}", config.getSkillName(), config.getSkillId());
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
        return new HashMap<>(skillConfigs);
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
        Map<Integer, EffectConfig> next = new HashMap<>(effectConfigs);
        registerEffectConfigTo(cfg, next);
        effectConfigs = next;
    }

    /** 把独立效果配置写入本批局部快照。 */
    private void registerEffectConfigTo(EffectConfig cfg, Map<Integer, EffectConfig> effects) {
        effects.put(cfg.getEffectId(), cfg);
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

        Map<Integer, SkillConfig> nextSkills = new HashMap<>();
        Map<SkillType, List<SkillConfig>> nextByType = new HashMap<>();
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSNewSkillCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSNewSkillCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode NewSkillCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            SkillConfig parsed = toSkillConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            addSkillConfigTo(parsed, nextSkills, nextByType, nextEffects);
            ok++;
        }

        skillConfigs = nextSkills;
        skillsByType = nextByType;
        effectConfigs = nextEffects;

        LOGGER.info("Load NewSkillCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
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

        SkillConfig cfg = new SkillConfig(skillId, "Skill#" + skillId, campRelationService,
            battleUnitImpactService, skillTypeService);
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
            cfg.getReleaseWay() != ReleaseWay.NO_TARGET
                && cfg.getEffectiveSkillTargetCate() != SkillTargetCate.SELF);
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

    // ==================== C++ 表配置加载：NotifySkillModelAccountCfgCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelAccountCfgCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelAccountCfg`。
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
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelAccountCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelAccountCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelAccountCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toAccountEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelAccountCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelMoveCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelMoveCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelMoveCfg`。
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
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelMoveCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelMoveCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelMoveCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toMoveEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelMoveCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelEmitCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelEmitCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelEmitCfg`。
     */
    public void loadSkillModelEmitCfgList(CSToSS.NotifySkillModelEmitCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelEmitCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelEmitCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelEmitCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toEmitEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelEmitCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelRangeCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelRangeCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelRangeCfg`。
     */
    public void loadSkillModelRangeCfgList(CSToSS.NotifySkillModelRangeCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelRangeCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelRangeCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelRangeCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toRangeEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelRangeCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelLeadingCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelLeadingCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelLeadingCfg`。
     */
    public void loadSkillModelLeadingCfgList(CSToSS.NotifySkillModelLeadingCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelLeadingCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelLeadingCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelLeadingCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toLeadingEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelLeadingCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelBufCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelBufCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelBufCfg`。
     */
    public void loadSkillModelBufCfgList(CSToSS.NotifySkillModelBufCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelBufCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelBufCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelBufCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toBufEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelBufCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelSummonCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelSummonCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModuleSummonCfg`。
     */
    public void loadSkillModelSummonCfgList(CSToSS.NotifySkillModelSummonCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModuleSummonCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModuleSummonCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelSummonCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toSummonEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelSummonCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelSwitchCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelSwitchCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelSwitchCfg`。
     */
    public void loadSkillModelSwitchCfgList(CSToSS.NotifySkillModelSwitchCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelSwitchCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelSwitchCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelSwitchCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toSwitchEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelSwitchCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelPurificationCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelPurificationCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelPurificationCfg`。
     */
    public void loadSkillModelPurificationCfgList(CSToSS.NotifySkillModelPurificationCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelPurificationCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelPurificationCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelPurificationCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toPurificationEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelPurificationCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    // ==================== C++ 表配置加载：NotifySkillModelLinkCfgList（msgpack 共享 POJO） ====================

    /**
     * 对齐 C++：CS 下发 `NotifySkillModelLinkCfgList`，cfg[i] 为 msgpack 编码的共享 POJO `SSkillModelLinkCfg`。
     */
    public void loadSkillModelLinkCfgList(CSToSS.NotifySkillModelLinkCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, EffectConfig> nextEffects = new HashMap<>(effectConfigs);

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SSkillModelLinkCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SSkillModelLinkCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[SkillConfig] failed to decode SkillModelLinkCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            EffectConfig parsed = toLinkEffectConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            registerEffectConfigTo(parsed, nextEffects);
            ok++;
        }

        effectConfigs = nextEffects;

        LOGGER.info("Load SkillModelLinkCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /** SSkillModelAccountCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toAccountEffectConfig(SSkillModelAccountCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        // 对齐 C++ SSkillEffectlBaseCfg.asSkillModelList[]：Account 的命中链
        NextListParsed hitNext = parseNextList(src.skillModelList);

        // ---- SEffectInfo ----
        SEffectInfo effectInfo = src.effectInfo != null ? src.effectInfo : new SEffectInfo();
        int effectCate = effectInfo.effectCate;
        int baseValue = effectInfo.effectBaseValue;
        boolean ifBlastAttack = effectInfo.ifBlastAttack;
        int blastAttPercent = effectInfo.blastAttPercent;
        int blastAttRate = effectInfo.blastAttRate;

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelAccount#" + effectId);
        cfg.setBaseValue(baseValue);

        applyBaseEffectCfg(src, cfg);

        // 对齐 C++：Account 模块的 effect cate 决定伤害/治疗/属性改变。
        applyEffectCateToConfig(effectCate, cfg);

        // 对齐 C++：暴击配置（仅对“技能效果自身的暴击”生效；普攻会额外叠加基础暴击属性）
        cfg.setBlastRatePermille(blastAttPercent);
        cfg.setBlastDamageRatePermille(blastAttRate);
        cfg.setCanCrit(ifBlastAttack || blastAttPercent > 0);

        // 加算（Add Cacu）：eEffectAddCacuCate[i] 与 eEffectAddCacuValue[i] 一一对应
        for (int i = 0; i < effectInfo.addCacuCate.length; i++) {
            EffectCaculateCate cate = EffectCaculateCate.fromCode(effectInfo.addCacuCate[i]);
            if (cate == EffectCaculateCate.NONE) {
                continue;
            }
            if (effectInfo.addCacuValue[i] == 0) {
                continue;
            }
            cfg.addAdditiveCaculateModifier(cate, effectInfo.addCacuValue[i]);
        }

        // 乘算（Mult Cacu）：eEffectMultCacuCate[i] 与 eEffectMultCacuValue[i] 一一对应
        for (int i = 0; i < effectInfo.multCacuCate.length; i++) {
            EffectCaculateCate cate = EffectCaculateCate.fromCode(effectInfo.multCacuCate[i]);
            if (cate == EffectCaculateCate.NONE) {
                continue;
            }
            if (effectInfo.multCacuValue[i] == 0) {
                continue;
            }
            cfg.addMultiplicativeCaculateModifier(cate, effectInfo.multCacuValue[i]);
        }

        if (!hitNext.ids.isEmpty()) {
            cfg.setHitNextEffectIds(hitNext.ids);
        }
        if (!hitNext.cfgs.isEmpty()) {
            cfg.setHitNextEffects(hitNext.cfgs);
        }

        return cfg;
    }

    /** SSkillModelMoveCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toMoveEffectConfig(SSkillModelMoveCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        // 对齐 C++ SSkillEffectlBaseCfg.asSkillModelList[]：Move 的结束链（MoveEffect 正常结束时触发）
        NextListParsed endNext = parseNextList(src.skillModelList);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelMove#" + effectId);
        cfg.setEffectType(EffectType.MOVE);

        applyBaseEffectCfg(src, cfg);

        cfg.setMoveUseMp(src.useMP);
        cfg.setMoveUseHp(src.useHP);
        cfg.setMoveUseCp(src.useCP);
        cfg.setMoveType(src.moveType);
        cfg.setMovedTargetType(src.movedTargetType);
        cfg.setMoveToTargetType(src.moveToTargetType);
        cfg.setMoveAngleDeg(src.angle);
        cfg.setMoveDistance(src.distance);
        cfg.setMoveSpeed(src.speed);

        if (!endNext.ids.isEmpty()) {
            cfg.setEndNextEffectIds(endNext.ids);
        }
        if (!endNext.cfgs.isEmpty()) {
            cfg.setEndNextEffects(endNext.cfgs);
        }

        return cfg;
    }

    /** SNextSkillEffectCfg[] → 后续效果链（字段名即契约） */
    private NextListParsed parseNextList(SNextSkillEffectCfg[] list) {
        List<Integer> ids = new ArrayList<>();
        List<NextEffectCfg> cfgs = new ArrayList<>();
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
                cfgs.add(new NextEffectCfg(next.skillEffectID, next.delay, dependedArr));
            }
        }

        return new NextListParsed(ids, cfgs);
    }

    private TargetType parseEffectTargetType(int targetTypeCode) {
        if (targetTypeCode == 1) {
            // 对齐 C++ `eSMTC_Self`：effect 级 camp 过滤实际表示"非敌方/同阵营"，不是严格 `caster==target`。
            return TargetType.ALLY;
        }
        if (targetTypeCode == 3) {
            return TargetType.ALL;
        }
        return TargetType.ENEMY;
    }

    /**
     * 对齐 C++ SSkillEffectlBaseCfg：把公共前缀字段落到 EffectConfig。
     * <p>
     * 字段对应关系（C++ 名 ↔ POJO 名）：bIsCoolDown↔isCoolDown、n32TriggerRate↔triggerRate、
     * bIfAffectBuilding/Hero/Monster↔ifAffect*、eTargetType↔targetType、
     * n32ReleaseTimeDelay↔releaseTimeDelay。
     */
    private void applyBaseEffectCfg(SSkillModelBaseCfg src, EffectConfig cfg) {
        if (cfg == null || src == null) {
            return;
        }

        cfg.setCooldownEnabled(src.isCoolDown);

        // 对齐 C++：触发概率为千分比（0 表示必触发）
        if (src.triggerRate <= 0) {
            cfg.setTriggerChance(1.0f);
        } else {
            cfg.setTriggerChance(Math.max(0.0f, Math.min(1.0f, src.triggerRate / 1000.0f)));
        }

        cfg.setAffectBuilding(src.ifAffectBuilding);
        cfg.setAffectHero(src.ifAffectHero);
        cfg.setAffectMonster(src.ifAffectMonster);
        cfg.setTargetType(parseEffectTargetType(src.targetType));
        cfg.setTriggerDelay(Math.max(0, src.releaseTimeDelay));
    }

    /** SSkillModelLeadingCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toLeadingEffectConfig(SSkillModelLeadingCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        // Leading：成功结束触发 endModelList（复用 base.asSkillModelList）
        NextListParsed endNext = parseNextList(src.skillModelList);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelLeading#" + effectId);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(Math.max(0, src.leadingTime));
        cfg.setLeadingCheckTargetState(src.isCheckTargetSta);
        // 已核对：C++ 在 SSSkillEffect_Leading.h:19-20 使用这两个字段
        // （IsCanStopUsing = bIsCanBreak && !bIsCanMove，IfCanMove = bIsCanMove），
        // Java 消费端为 LeadingEffect#canStopUsing / SkillEffect#ifCanMove。
        // 旧 struct 链路因 CS 侧 putBase 未写 offset 19/20 而恒为 false（偏离 C++），
        // 改走 msgpack 后按 POJO 值生效，与 C++ 一致。
        cfg.setEffectCanMove(src.isCanMove);
        cfg.setEffectCanBreak(src.isCanBreak);

        applyBaseEffectCfg(src, cfg);

        if (!endNext.ids.isEmpty()) {
            cfg.setEndNextEffectIds(endNext.ids);
        }
        if (!endNext.cfgs.isEmpty()) {
            cfg.setEndNextEffects(endNext.cfgs);
        }

        return cfg;
    }

    /** SSkillModelEmitCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toEmitEffectConfig(SSkillModelEmitCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        // Emit：命中触发 hitModelList（复用 base.asSkillModelList）
        NextListParsed hitNext = parseNextList(src.skillModelList);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelEmit#" + effectId);
        cfg.setEffectType(EffectType.FLY);

        applyBaseEffectCfg(src, cfg);

        cfg.setProjectileSpeed(Math.max(0f, (float) src.projFlySpeed));

        cfg.setFlyPar3(src.flyPar3);
        cfg.setProjectilePenetrate(src.isPenetrate);
        cfg.setDuration(Math.max(0, src.projectileLifeTime));
        cfg.setProjectileCollideRadius(Math.max(0f, (float) src.projectileCollideRadius));
        cfg.setProjectileNum(Math.max(1, src.projectileNum));
        cfg.setProjectileAngleDeg(src.projectileAngle);

        // Bounce 语义：flyPar1/2
        cfg.setBounceMaxCount(Math.max(0, src.flyPar1));
        cfg.setBounceSearchRange(Math.max(0f, (float) src.flyPar2));

        // EmitType
        if (src.emitType == 2) {
            cfg.setFlyEmitType(FlyEmitType.DIRECT);
        } else if (src.emitType == 3) {
            cfg.setFlyEmitType(FlyEmitType.BOOMERANG);
        } else if (src.emitType == 4) {
            cfg.setFlyEmitType(FlyEmitType.BOUNCE);
        } else if (src.emitType == 5) {
            cfg.setFlyEmitType(FlyEmitType.BOUNCE_NO_REPEAT);
        } else if (src.emitType == 6) {
            cfg.setFlyEmitType(FlyEmitType.AREA);
        } else if (src.emitType == 7) {
            cfg.setFlyEmitType(FlyEmitType.AUTO_FIND);
        } else {
            cfg.setFlyEmitType(FlyEmitType.FOLLOW);
        }

        if (!hitNext.ids.isEmpty()) {
            cfg.setHitNextEffectIds(hitNext.ids);
        }
        if (!hitNext.cfgs.isEmpty()) {
            cfg.setHitNextEffects(hitNext.cfgs);
        }

        return cfg;
    }

    /** SSkillModelRangeCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toRangeEffectConfig(SSkillModelRangeCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        // Range：按 interval 命中触发 intervalModelList（复用 base.asSkillModelList）
        NextListParsed intervalNext = parseNextList(src.skillModelList);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelRange#" + effectId);
        cfg.setEffectType(EffectType.RANGE);

        applyBaseEffectCfg(src, cfg);

        // AOE 中心
        if (src.skillAOECate == 2) {
            cfg.setSkillAoeCate(SkillAOECate.TARGET_CENTER);
        } else if (src.skillAOECate == 3) {
            cfg.setSkillAoeCate(SkillAOECate.FIX_DIST_EX);
        } else {
            cfg.setSkillAoeCate(SkillAOECate.SELF_CENTER);
        }

        // 形状
        if (src.skillShapeType == 2) {
            cfg.setRangeShapeType(RangeShapeType.RECTANGLE);
        } else if (src.skillShapeType == 3) {
            cfg.setRangeShapeType(RangeShapeType.SECTOR);
        } else if (src.skillShapeType == 1) {
            cfg.setRangeShapeType(RangeShapeType.CIRCLE);
        } else {
            cfg.setRangeShapeType(null);
        }

        cfg.setRangePar1((float) src.rangePar1);
        cfg.setRangePar2((float) src.rangePar2);
        cfg.setMaxTargets(src.maxEffectObj > 0 ? src.maxEffectObj : cfg.getMaxTargets());
        cfg.setDuration(Math.max(0, src.lifeTime));
        cfg.setIntervalTime(Math.max(0, src.rangeInterval));
        cfg.setReleaseDist((float) src.releaseDist);
        cfg.setRangeTimes(src.rangeTimes);

        // 对齐 C++：bIfHasEffect 控制 Range 是否作为“有表现的场域效果”对外同步。
        cfg.setRangeHasEffect(src.ifHasEffect);

        if (!intervalNext.ids.isEmpty()) {
            cfg.setIntervalNextEffectIds(intervalNext.ids);
        }
        if (!intervalNext.cfgs.isEmpty()) {
            cfg.setIntervalNextEffects(intervalNext.cfgs);
        }

        return cfg;
    }

    /** SSkillModuleSummonCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toSummonEffectConfig(SSkillModuleSummonCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        List<Integer> npcIds = new ArrayList<>();
        List<Integer> npcNums = new ArrayList<>();

        int totalNum = 0;
        for (int i = 0; i < src.npcId.length; i++) {
            int npcType = src.npcId[i];
            int n = src.summonNum[i];
            if (npcType > 0 && n > 0) {
                npcIds.add(npcType);
                npcNums.add(n);
                totalNum += n;
            }
        }

        // 兼容旧实现：仍保留 baseValue/maxTargets 的粗粒度映射
        int npcId0 = !npcIds.isEmpty() ? npcIds.get(0) : src.npcId[0];

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelSummon#" + effectId);
        cfg.setEffectType(EffectType.SUMMON);

        applyBaseEffectCfg(src, cfg);

        cfg.setBaseValue(Math.max(1, npcId0));
        cfg.setMaxTargets(Math.max(1, totalNum));
        cfg.setDuration(Math.max(0, src.lifeTime));

        // 对齐 C++ SSkillModuleSummonCfg：type/way/npcIds/nums/distance
        cfg.setSummonType(src.summonType);
        cfg.setSummonWayType(src.summonWayType);
        cfg.setSummonNpcTypeIds(npcIds);
        cfg.setSummonNums(npcNums);
        cfg.setSummonDistance(src.distance);

        return cfg;
    }

    /** SSkillModelSwitchCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toSwitchEffectConfig(SSkillModelSwitchCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        List<Integer> passiveIds = new ArrayList<>();
        for (int pid : src.passitiveEffectList) {
            if (pid > 0) {
                passiveIds.add(pid);
            }
        }

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelSwitch#" + effectId);
        cfg.setEffectType(EffectType.SWITCH);

        applyBaseEffectCfg(src, cfg);

        cfg.setSwitchPassiveSkillIds(passiveIds);

        return cfg;
    }

    /** SSkillModelPurificationCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toPurificationEffectConfig(SSkillModelPurificationCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;
        int purType = src.purType;

        List<Integer> purParams = new ArrayList<>();
        for (int p : src.purParameters) {
            if (p != 0) {
                purParams.add(p);
            }
        }

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelPurify#" + effectId + "#type" + purType);
        cfg.setEffectType(EffectType.PURIFY);

        applyBaseEffectCfg(src, cfg);

        // 对齐 C++ SSkillModelPurificationCfg：ePurType + lPurParameters[] + n32MaxNum
        cfg.setPurificationType(PurificationType.fromCode(purType));
        cfg.setPurificationParameters(purParams);
        cfg.setPurificationMaxNum(Math.max(0, src.maxNum));

        return cfg;
    }

    /** SSkillModelLinkCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toLinkEffectConfig(SSkillModelLinkCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        NextListParsed breakNext = parseNextList(src.breakModelList);
        NextListParsed finishNext = parseNextList(src.finishModelList);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setEffectName("SkillModelLink#" + effectId);
        cfg.setEffectType(EffectType.LINK);

        applyBaseEffectCfg(src, cfg);

        cfg.setLinkCanBeBreak(src.ifCanBeBreak);
        cfg.setLinkUseCasterPosAsStartPoint(src.startPointType == 1);
        cfg.setRange(Math.max(0f, (float) src.farthestDistance));
        cfg.setDuration(Math.max(0, src.lastTime));

        if (!breakNext.ids.isEmpty()) {
            cfg.setLinkBreakNextEffectIds(breakNext.ids);
        }
        if (!breakNext.cfgs.isEmpty()) {
            cfg.setLinkBreakNextEffects(breakNext.cfgs);
        }

        if (!finishNext.ids.isEmpty()) {
            cfg.setLinkFinishNextEffectIds(finishNext.ids);
        }
        if (!finishNext.cfgs.isEmpty()) {
            cfg.setLinkFinishNextEffects(finishNext.cfgs);
        }

        return cfg;
    }

    /** SSkillModelBufCfg → EffectConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private EffectConfig toBufEffectConfig(SSkillModelBufCfg src) {
        if (src == null || src.skillModelID <= 0) {
            return null;
        }

        int effectId = src.skillModelID;

        NextListParsed startNext = parseNextList(src.startModelList);
        NextListParsed intervalNext = parseNextList(src.intervalModelList);
        NextListParsed endNext = parseNextList(src.endModelList);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectId(effectId);
        cfg.setSkillModelBufCfg(true);
        cfg.setEffectName("SkillModelBuff#" + effectId);

        // eBuffType：0=other，1=positive，2=negative
        if (src.buffType == 2) {
            cfg.setEffectType(EffectType.DEBUFF);
        } else {
            cfg.setEffectType(EffectType.BUFF);
        }

        applyBaseEffectCfg(src, cfg);

        cfg.setDuration(Math.max(0, src.effectLastTick));
        cfg.setIntervalTime(Math.max(0, src.effectInterval));

        // ReplaceType 映射（对齐 C++ EReplaceType）
        if (src.replaceType == 1) {
            cfg.setReplaceType(ReplaceType.FORBID);
        } else if (src.replaceType == 2) {
            cfg.setReplaceType(ReplaceType.RESET);
        } else if (src.replaceType == 3) {
            cfg.setReplaceType(ReplaceType.SINGLE_CALCULATE);
        } else {
            cfg.setReplaceType(ReplaceType.NONE);
        }

        cfg.setReplaceTimes(Math.max(0, src.replaceTimes));
        cfg.setRejectId(Math.max(0, src.rejectId));
        cfg.setReplaceId(Math.max(0, src.replaceId));
        cfg.setClearAtDie(src.ifClearAtDie);

        if (!startNext.ids.isEmpty()) {
            cfg.setStartNextEffectIds(startNext.ids);
        }
        if (!startNext.cfgs.isEmpty()) {
            cfg.setStartNextEffects(startNext.cfgs);
        }

        if (!intervalNext.ids.isEmpty()) {
            cfg.setIntervalNextEffectIds(intervalNext.ids);
        }
        if (!intervalNext.cfgs.isEmpty()) {
            cfg.setIntervalNextEffects(intervalNext.cfgs);
        }

        if (!endNext.ids.isEmpty()) {
            cfg.setEndNextEffectIds(endNext.ids);
        }
        if (!endNext.cfgs.isEmpty()) {
            cfg.setEndNextEffects(endNext.cfgs);
        }

        // ---- SEffectInfo ----
        // 对齐 C++ SSkillModelBufCfg::sEffectInfo（用于 Purify(byEffect) 等按 EffectCate 策略）。
        SEffectInfo effectInfo = src.effectInfo != null ? src.effectInfo : new SEffectInfo();
        cfg.setEffectCateCode(effectInfo.effectCate);
        cfg.setBaseValue(effectInfo.effectBaseValue);

        return cfg;
    }

    private void applyEffectCateToConfig(int effectCate, EffectConfig cfg) {

        // 对齐 C++ enum EEffectCate（见 FBAll_Const.h）
        if (effectCate == 1) { // eEffectCate_PhyHurt
            cfg.setEffectType(EffectType.DAMAGE);
            cfg.setDamageType(EffectDamageType.PHYSICAL);
        } else if (effectCate == 2) { // eEffectCate_MagicHurt
            cfg.setEffectType(EffectType.DAMAGE);
            cfg.setDamageType(EffectDamageType.MAGIC);
        } else if (effectCate == 29) { // eEffectCate_TrueHurt
            cfg.setEffectType(EffectType.DAMAGE);
            cfg.setDamageType(EffectDamageType.TRUE);
        } else if (effectCate == 3) { // eEffectCate_CurHP
            cfg.setEffectType(EffectType.HEAL);
        } else {
            // 其他类型（属性改变/控制等）在 Java 侧后续再细化；先落到 BUFF，保证链式展开不 NPE。
            cfg.setEffectType(EffectType.BUFF);
        }
    }

    /** 把技能配置内嵌效果写入本批局部快照。 */
    private void indexEffectConfigsTo(SkillConfig skillConfig, Map<Integer, EffectConfig> effects) {
        if (skillConfig == null) {
            return;
        }
        indexEffectConfigListTo(skillConfig.getEffects(), effects);
        indexEffectConfigListTo(skillConfig.getIntervalEffects(), effects);
    }

    /** 把效果配置列表写入本批局部快照。 */
    private void indexEffectConfigListTo(List<EffectConfig> list, Map<Integer, EffectConfig> effects) {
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
            effects.put(id, ec);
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
        skillConfigs = new HashMap<>();
        effectConfigs = new HashMap<>();
        skillsByType = new HashMap<>();
        initializeDefaultConfigs();
        LOGGER.info("Reloaded skill configs");
    }

    /**
     * 从文件加载配置（预留接口）
     */
    public void loadFromFile(String configPath) {
        // TODO: 实现从配置文件加载技能配置
        LOGGER.info("Loading skill configs from file: path={}", configPath);
    }

    /**
     * 保存配置到文件（预留接口）
     */
    public void saveToFile(String configPath) {
        // TODO: 实现保存技能配置到文件
        LOGGER.info("Saving skill configs to file: path={}", configPath);
    }

    /** 供显式装配入口取得本场阵营判定服务。 */
    public CampRelationService getCampRelationService() {
        return campRelationService;
    }
}
