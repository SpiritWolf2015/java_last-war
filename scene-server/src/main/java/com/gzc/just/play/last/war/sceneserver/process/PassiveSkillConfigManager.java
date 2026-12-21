package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadFormatException;
import com.gzc.just.play.last.war.common.config.cs.SNextSkillEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConsts;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;

/**
 * 被动技能配置管理器。
 * <p>
 * 对齐 C++：支持 CS 下发 `NotifyPassitiveSkillCfgList` 以及三类 `SSPassiveEffectCfg_*`。
 * <p>
 * payload 由 CS 侧用 {@link ConfigPayloadCodec} 编码为 msgpack，本类只读取解码后的共享 POJO 字段。
 */
public class PassiveSkillConfigManager implements ProcessService {

    private final PassiveEffectConfigService passiveEffectConfigService = new PassiveEffectConfigService();

    private final PassiveSkillConfigService passiveSkillConfigService = new PassiveSkillConfigService();

    private final PassiveSkillTriggerTypeService passiveSkillTriggerTypeService = new PassiveSkillTriggerTypeService();

    private static final Logger LOGGER = LoggerFactory.getLogger(PassiveSkillConfigManager.class);

    /** 配置 payload 编解码器（CS 与 SS 共用，见 ConfigPayloadCodec） */
    ConfigPayloadCodec codec;

    private final Map<Integer, PassiveSkillConfig> configs = new ConcurrentHashMap<>();

    /** passiveEffectId -> cfg（由 NotifyPassitiveEffect*CfgList 下发）。 */
    private final Map<Integer, PassiveEffectConfig> passiveEffectConfigs = new ConcurrentHashMap<>();

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public PassiveSkillConfigManager() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public PassiveSkillConfigManager(ConfigPayloadCodec codec) {
        this.codec = codec;
    }

    public PassiveSkillConfig getConfig(int passiveSkillId) {
        if (passiveSkillId <= 0) {
            return null;
        }
        return configs.get(passiveSkillId);
    }

    public PassiveEffectConfig getPassiveEffectConfig(int passiveEffectId) {
        if (passiveEffectId <= 0) {
            return null;
        }
        return passiveEffectConfigs.get(passiveEffectId);
    }

    public void register(PassiveSkillConfig cfg) {
        if (cfg == null || cfg.getPassiveSkillId() <= 0) {
            return;
        }
        configs.put(cfg.getPassiveSkillId(), cfg);
        LOGGER.debug("register passiveSkillCfg: id={} triggers={}", cfg.getPassiveSkillId(),
            passiveSkillConfigService.getTriggerTypes(cfg));
    }

    public void unregister(int passiveSkillId) {
        if (passiveSkillId > 0) {
            configs.remove(passiveSkillId);
        }
    }

    public void registerPassiveEffect(PassiveEffectConfig cfg) {
        if (cfg == null || cfg.getEffectId() <= 0) {
            return;
        }
        passiveEffectConfigs.put(cfg.getEffectId(), cfg);
    }

    public void loadPassitiveSkillCfgList(CSToSS.NotifyPassitiveSkillCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;

        for (int i = 0; i < msg.getCfgCount(); i++) {
            SPassiveSkillCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SPassiveSkillCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[PassiveConfig] failed to decode PassiveSkillCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            PassiveSkillConfig parsed = toPassiveSkillConfig(src);
            if (parsed == null) {
                bad++;
                continue;
            }
            register(parsed);
            ok++;
        }

        LOGGER.info("Load PassiveSkillCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectBloodSeekCfgList(CSToSS.NotifyPassitiveEffectBloodSeekCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SPassiveEffectCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SPassiveEffectCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[PassiveConfig] failed to decode PassiveEffectBloodSeekCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            PassiveEffectConfig cfg = toPassiveEffectConfig(src, PassiveEffectType.BLOOD_SEEK);
            if (cfg == null) {
                bad++;
                continue;
            }
            registerPassiveEffect(cfg);
            ok++;
        }

        LOGGER.info("Load PassiveEffectBloodSeekCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectReboundCfgList(CSToSS.NotifyPassitiveEffectReboundCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SPassiveEffectCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SPassiveEffectCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[PassiveConfig] failed to decode PassiveEffectReboundCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            PassiveEffectConfig cfg = toPassiveEffectConfig(src, PassiveEffectType.REBOUND);
            if (cfg == null) {
                bad++;
                continue;
            }
            registerPassiveEffect(cfg);
            ok++;
        }

        LOGGER.info("Load PassiveEffectReboundCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectReliveCfgList(CSToSS.NotifyPassitiveEffectReliveCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SPassiveEffectCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SPassiveEffectCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[PassiveConfig] failed to decode PassiveEffectReliveCfg index={} reason={}", i,
                    e.getMessage());
                bad++;
                continue;
            }
            PassiveEffectConfig cfg = toReliveEffectConfig(src);
            if (cfg == null) {
                bad++;
                continue;
            }
            registerPassiveEffect(cfg);
            ok++;
        }

        LOGGER.info("Load PassiveEffectReliveCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /** SPassiveSkillCfg → PassiveSkillConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private PassiveSkillConfig toPassiveSkillConfig(SPassiveSkillCfg src) {
        if (src == null || src.passiveSkillID <= 0) {
            return null;
        }

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(src.passiveSkillID);
        // 射程类型（XML 键 eEffectiveAttackWay）：SS 侧承接后供挂载过滤使用，缺省 0=ALL。
        cfg.setRangeType(src.rangeType);
        passiveSkillConfigService.setConsumeCp(cfg, Math.max(0, src.useCP));
        passiveSkillConfigService.setConsumeMp(cfg, Math.max(0, src.useMP));
        passiveSkillConfigService.setConsumeHp(cfg, Math.max(0, src.useHP));
        passiveSkillConfigService.setCooldownMs(cfg, Math.max(0, src.cooldown));
        passiveSkillConfigService.setTriggerRatePermille(cfg, Math.max(0, Math.min(1000, src.triggerRate)));
        passiveSkillConfigService.setTriggerInterval(cfg, Math.max(1, src.triggerInterval));
        cfg.setAffectBuilding(src.ifAffectBuilding);
        cfg.setAffectHero(src.ifAffectHero);
        cfg.setAffectMonster(src.ifAffectMonster);
        // XML 键 bIfRemoveWhenDie（C++ offset=304）
        cfg.setEffectWhenDead(src.ifEffectOnDis);
        cfg.setHasReleaseEffect(src.ifHasReleaseEffect);
        cfg.setSendCooldown(src.ifSendColdDown);
        // XML 键 bIfHasStartEffect（C++ offset=3828）：旧 offset 解析没有读这个字段，本次补齐。
        // 已核对：C++ SSPassiveSkill.cpp:301（OnAdd → AddChildSightObject）与
        // :313（OnRemove → RemoveChildSightObject）使用该字段，
        // Java 消费端为被动挂载/卸载时的 ChildSightObject 通知。
        cfg.setHasStartEffect(src.ifHasStartEffect);

        // ePassiveSkillTargetType（C++ offset=300）
        if (src.passiveSkillTargetType == 2) {
            passiveSkillConfigService.setTargetType(cfg, PassiveSkillTargetType.TRIGGER);
        } else if (src.passiveSkillTargetType == 3) {
            passiveSkillConfigService.setTargetType(cfg, PassiveSkillTargetType.BOTH);
        } else {
            passiveSkillConfigService.setTargetType(cfg, PassiveSkillTargetType.SELF);
        }

        // lePassiveSkillTriggerType[64]
        int[] triggerCodes = src.triggerType != null ? src.triggerType : new int[0];
        for (int i = 0; i < triggerCodes.length && i < PassiveConsts.C_MAX_TRIGGER; i++) {
            PassiveSkillTriggerType t = passiveSkillTriggerTypeService.fromCode(triggerCodes[i]);
            if (t != null && t != PassiveSkillTriggerType.NONE && t != PassiveSkillTriggerType.MAX) {
                passiveSkillConfigService.addTriggerType(cfg, t);
            }
        }

        // asStartSkillModelList / asEndSkillModelList / asSkillModelList（三组事件串，各 16 槽）
        passiveSkillConfigService.setStartNextEffectIds(cfg, toNextEffectIds(src.startSkillModelList));
        passiveSkillConfigService.setEndNextEffectIds(cfg, toNextEffectIds(src.endSkillModelList));
        passiveSkillConfigService.setTriggerNextEffectIds(cfg, toNextEffectIds(src.skillModelList));

        // PassitiveEventID：被动效果 id 列表
        List<PassiveEffectConfig> effects = new ArrayList<>();
        int[] effectIds = src.passitiveEffectList != null ? src.passitiveEffectList : new int[0];
        for (int peid : effectIds) {
            if (peid <= 0) {
                continue;
            }
            PassiveEffectConfig ec = passiveEffectConfigs.get(peid);
            if (ec == null) {
                // 尽量不打断：先忽略（等待后续 cfg list 到齐）
                continue;
            }
            effects.add(ec);
        }
        passiveSkillConfigService.setPassiveEffects(cfg, effects);

        return cfg;
    }

    /** SNextSkillEffectCfg[] → 后续效果 id 列表（只取 id>0 的槽位） */
    private List<Integer> toNextEffectIds(SNextSkillEffectCfg[] list) {
        List<Integer> ids = new ArrayList<>();
        if (list == null) {
            return ids;
        }
        for (SNextSkillEffectCfg next : list) {
            if (next != null && next.skillEffectID > 0) {
                ids.add(next.skillEffectID);
            }
        }
        return ids;
    }

    /**
     * SPassiveEffectCfg → PassiveEffectConfig（bloodseek / rebound 共用：id + base + 三个千分比）。
     * 字段名即契约，不再依赖 struct 字节 offset。
     */
    private PassiveEffectConfig toPassiveEffectConfig(SPassiveEffectCfg src, PassiveEffectType type) {
        if (src == null || src.passitiveEffectID <= 0) {
            return null;
        }

        PassiveEffectConfig cfg = new PassiveEffectConfig();
        cfg.setEffectId(src.passitiveEffectID);
        cfg.setType(type);
        cfg.setBase(src.baseValue);
        // XML 键 n32HarmRate / n32TargetLifeRate / n32SelfLifeRate
        passiveEffectConfigService.setPercentPermille(cfg, src.percent);
        passiveEffectConfigService.setTargetMaxHpPercentPermille(cfg, src.targetHealthPercent);
        passiveEffectConfigService.setSelfMaxHpPercentPermille(cfg, src.selfHealthPercent);
        return cfg;
    }

    /** SPassiveEffectCfg → PassiveEffectConfig（relive：id + 等待时间 + HP/MP 双组基数与千分比） */
    private PassiveEffectConfig toReliveEffectConfig(SPassiveEffectCfg src) {
        if (src == null || src.passitiveEffectID <= 0) {
            return null;
        }

        PassiveEffectConfig cfg = new PassiveEffectConfig();
        cfg.setEffectId(src.passitiveEffectID);
        cfg.setType(PassiveEffectType.RELIVE);
        passiveEffectConfigService.setWaitMillis(cfg, src.waitMilSec);
        passiveEffectConfigService.setHpBase(cfg, src.baseHP);
        passiveEffectConfigService.setHpPercentPermille(cfg, src.percentHP);
        passiveEffectConfigService.setMpBase(cfg, src.baseMP);
        passiveEffectConfigService.setMpPercentPermille(cfg, src.percentMP);
        return cfg;
    }

    /**
     * 仅用于单测/离线环境。
     */
    public void clearAll() {
        configs.clear();
        passiveEffectConfigs.clear();
    }
}
