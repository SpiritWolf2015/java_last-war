package com.gzc.just.play.last.war.sceneserver.passive;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import com.google.protobuf.ByteString;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 被动技能配置管理器。
 * <p>
 * 对齐 C++：支持 CS 下发 `NotifyPassitiveSkillCfgList` 以及三类 `SSPassiveEffectCfg_*`。
 */
public class PassiveSkillConfigManager {

    private static final Logger log = LoggerFactory.getLogger(PassiveSkillConfigManager.class);

    private static final PassiveSkillConfigManager INSTANCE = new PassiveSkillConfigManager();

    public static PassiveSkillConfigManager getInstance() {
        return INSTANCE;
    }

    private final Map<Integer, PassiveSkillConfig> configs = new ConcurrentHashMap<>();

    /** passiveEffectId -> cfg（由 NotifyPassitiveEffect*CfgList 下发）。 */
    private final Map<Integer, PassiveEffectConfig> passiveEffectConfigs = new ConcurrentHashMap<>();

    // C++ 常量：c_n32MaxNextSkillEffectCfgNum / n_cPassiveSkillTriggerNum
    private static final int C_MAX_NEXT = 16;
    private static final int C_MAX_TRIGGER = 64;

    // C++ 结构：SSNextSkillEffectCfg = UINT32 + INT32 + INT32[16]
    private static final int C_NEXT_EFFECT_CFG_BYTES = 4 + 4 + (4 * C_MAX_NEXT); // 72

    // C++ 结构：SSPassiveSkilllCfg（按 FBAll_Const.h 推导的 memcpy 长度）
    private static final int C_PASSIVE_SKILL_CFG_BYTES = 3832;

    private static final int C_BLOOD_SEEK_CFG_BYTES = 20;
    private static final int C_REBOUND_CFG_BYTES = 20;
    private static final int C_RELIVE_CFG_BYTES = 24;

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
        log.debug("register passiveSkillCfg: id={} triggers={}", cfg.getPassiveSkillId(), cfg.getTriggerTypes());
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
            ByteString raw = msg.getCfgBytes(i);
            PassiveSkillConfig parsed = parsePassiveSkillCfg(raw);
            if (parsed == null) {
                bad++;
                continue;
            }
            register(parsed);
            ok++;
        }

        log.info("Load PassiveSkillCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectBloodSeekCfgList(CSToSS.NotifyPassitiveEffectBloodSeekCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            PassiveEffectConfig cfg = parseBloodSeekCfg(msg.getCfgBytes(i));
            if (cfg == null) {
                bad++;
                continue;
            }
            registerPassiveEffect(cfg);
            ok++;
        }

        log.info("Load PassiveEffectBloodSeekCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectReboundCfgList(CSToSS.NotifyPassitiveEffectReboundCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            PassiveEffectConfig cfg = parseReboundCfg(msg.getCfgBytes(i));
            if (cfg == null) {
                bad++;
                continue;
            }
            registerPassiveEffect(cfg);
            ok++;
        }

        log.info("Load PassiveEffectReboundCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectReliveCfgList(CSToSS.NotifyPassitiveEffectReliveCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            PassiveEffectConfig cfg = parseReliveCfg(msg.getCfgBytes(i));
            if (cfg == null) {
                bad++;
                continue;
            }
            registerPassiveEffect(cfg);
            ok++;
        }

        log.info("Load PassiveEffectReliveCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    private PassiveSkillConfig parsePassiveSkillCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_PASSIVE_SKILL_CFG_BYTES) {
            log.warn("PassiveSkillCfg bytes too short: len={} expected>={} (skip)", bytes.length, C_PASSIVE_SKILL_CFG_BYTES);
            return null;
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int passiveSkillId = buf.getInt(0);
        if (passiveSkillId <= 0) {
            return null;
        }

        int useCp = buf.getInt(20);
        int useMp = buf.getInt(12);
        int useHp = buf.getInt(16);
        int cooldownMs = buf.getInt(24);



        // lePassiveSkillTriggerType[64]
        int triggerBase = 32;

        int triggerRatePermille = buf.getInt(288);
        int triggerInterval = buf.getInt(292);

        // BOOLEAN*3 在 296..298（bIfAffectBuilding/Hero/Monster）
        boolean affectBuilding = bytes[296] != 0;
        boolean affectHero = bytes[297] != 0;
        boolean affectMonster = bytes[298] != 0;

        int targetTypeCode = buf.getInt(300);
        boolean effectWhenDead = bytes[304] != 0;


        int startListOff = 308;
        int endListOff = startListOff + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT);
        int triggerListOff = endListOff + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT);
        int passiveEffectListOff = triggerListOff + (C_NEXT_EFFECT_CFG_BYTES * C_MAX_NEXT);
        boolean hasReleaseEffect = bytes[3829] != 0;
        boolean sendCooldown = bytes[3830] != 0;


        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveSkillId);
        cfg.setConsumeCp(Math.max(0, useCp));
        cfg.setConsumeMp(Math.max(0, useMp));
        cfg.setConsumeHp(Math.max(0, useHp));
        cfg.setCooldownMs(Math.max(0, cooldownMs));
        cfg.setTriggerRatePermille(Math.max(0, Math.min(1000, triggerRatePermille)));
        cfg.setTriggerInterval(Math.max(1, triggerInterval));
        cfg.setAffectBuilding(affectBuilding);
        cfg.setAffectHero(affectHero);
        cfg.setAffectMonster(affectMonster);
        cfg.setEffectWhenDead(effectWhenDead);
        cfg.setHasReleaseEffect(hasReleaseEffect);
        cfg.setSendCooldown(sendCooldown);



        // targetType
        switch (targetTypeCode) {
            case 2:
                cfg.setTargetType(PassiveSkillConfig.PassiveSkillTargetType.TRIGGER);
                break;
            case 3:
                cfg.setTargetType(PassiveSkillConfig.PassiveSkillTargetType.BOTH);
                break;
            case 1:
            default:
                cfg.setTargetType(PassiveSkillConfig.PassiveSkillTargetType.SELF);
                break;
        }

        // triggers
        for (int i = 0; i < C_MAX_TRIGGER; i++) {
            int code = buf.getInt(triggerBase + i * 4);
            PassiveSkillTriggerType t = PassiveSkillTriggerType.fromCode(code);
            if (t != null && t != PassiveSkillTriggerType.NONE && t != PassiveSkillTriggerType.MAX) {
                cfg.addTriggerType(t);
            }
        }

        cfg.setStartNextEffectIds(parseNextEffectIds(buf, startListOff));
        cfg.setEndNextEffectIds(parseNextEffectIds(buf, endListOff));
        cfg.setTriggerNextEffectIds(parseNextEffectIds(buf, triggerListOff));

        // passive effects
        List<PassiveEffectConfig> effects = new ArrayList<>();
        for (int i = 0; i < C_MAX_NEXT; i++) {
            int peid = buf.getInt(passiveEffectListOff + i * 4);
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
        cfg.setPassiveEffects(effects);

        return cfg;
    }

    private static List<Integer> parseNextEffectIds(ByteBuffer buf, int nextBaseOffset) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < C_MAX_NEXT; i++) {
            int off = nextBaseOffset + i * C_NEXT_EFFECT_CFG_BYTES;
            int id = buf.getInt(off);
            if (id > 0) {
                ids.add(id);
            }
        }
        return ids;
    }

    private PassiveEffectConfig parseBloodSeekCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_BLOOD_SEEK_CFG_BYTES) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int id = buf.getInt(0);
        if (id <= 0) {
            return null;
        }

        PassiveEffectConfig cfg = new PassiveEffectConfig();
        cfg.setEffectId(id);
        cfg.setType(PassiveEffectType.BLOOD_SEEK);
        cfg.setBase(buf.getInt(4));
        cfg.setPercentPermille(buf.getInt(8));
        cfg.setTargetMaxHpPercentPermille(buf.getInt(12));
        cfg.setSelfMaxHpPercentPermille(buf.getInt(16));
        return cfg;
    }

    private PassiveEffectConfig parseReboundCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_REBOUND_CFG_BYTES) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int id = buf.getInt(0);
        if (id <= 0) {
            return null;
        }

        PassiveEffectConfig cfg = new PassiveEffectConfig();
        cfg.setEffectId(id);
        cfg.setType(PassiveEffectType.REBOUND);
        cfg.setBase(buf.getInt(4));
        cfg.setPercentPermille(buf.getInt(8));
        cfg.setTargetMaxHpPercentPermille(buf.getInt(12));
        cfg.setSelfMaxHpPercentPermille(buf.getInt(16));
        return cfg;
    }

    private PassiveEffectConfig parseReliveCfg(ByteString raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        byte[] bytes = raw.toByteArray();
        if (bytes.length < C_RELIVE_CFG_BYTES) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int id = buf.getInt(0);
        if (id <= 0) {
            return null;
        }

        PassiveEffectConfig cfg = new PassiveEffectConfig();
        cfg.setEffectId(id);
        cfg.setType(PassiveEffectType.RELIVE);
        cfg.setWaitMillis(buf.getInt(4));
        cfg.setHpBase(buf.getInt(8));
        cfg.setHpPercentPermille(buf.getInt(12));
        cfg.setMpBase(buf.getInt(16));
        cfg.setMpPercentPermille(buf.getInt(20));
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

