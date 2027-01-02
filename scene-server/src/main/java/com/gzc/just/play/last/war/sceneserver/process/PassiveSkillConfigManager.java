package com.gzc.just.play.last.war.sceneserver.process;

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
import com.gzc.just.play.last.war.common.config.cs.SNextSkillEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConsts;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveEffectConfigQueryDao;

/**
 * 被动技能配置管理器。
 * <p>
 * 对齐 C++：支持 CS 下发 `NotifyPassitiveSkillCfgList` 以及三类 `SSPassiveEffectCfg_*`。
 * <p>
 * payload 由 CS 侧用 {@link ConfigPayloadCodec} 编码为 msgpack，本类只读取解码后的共享 POJO 字段。
 */
@Singleton
public class PassiveSkillConfigManager implements ProcessService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 被动效果配置约束能力，由编译期图注入。 */
    private final PassiveEffectConfigAccess passiveEffectConfigAccess;

    /** 被动技能配置约束能力，由编译期图注入。 */
    private final PassiveSkillConfigAccess passiveSkillConfigAccess;

    /** 被动技能触发类型查找服务，由编译期图注入。 */
    private final PassiveSkillTriggerTypeService passiveSkillTriggerTypeService;

    private static final Logger LOGGER = LoggerFactory.getLogger(PassiveSkillConfigManager.class);

    /** 配置 payload 编解码器（CS 与 SS 共用，见 ConfigPayloadCodec） */
    ConfigPayloadCodec codec;

    /** 被动效果配置 pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessPassiveEffectConfigQueryDao processPassiveEffectConfigQueryDao;

    /** 无契约配置表存储，由编译期图注入或单测默认构造。 */
    private final PassiveSkillConfigStore store;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public PassiveSkillConfigManager() {
        this.battleValueFactoryAccess = null;

        this.processPassiveEffectConfigQueryDao = null;
        this.passiveSkillTriggerTypeService = null;
        this.passiveEffectConfigAccess = null;
        this.passiveSkillConfigAccess = null;
        this.store = new PassiveSkillConfigStoreImpl();
    }

    /** 由编译期图构造，持有被动效果配置 pojo 的 dao 具名入口。 */
    @Inject
    public PassiveSkillConfigManager(ProcessPassiveEffectConfigQueryDao processPassiveEffectConfigQueryDao,
        PassiveSkillTriggerTypeService passiveSkillTriggerTypeService,
        PassiveEffectConfigAccess passiveEffectConfigAccess,
        PassiveSkillConfigAccess passiveSkillConfigAccess, BattleValueFactoryAccess battleValueFactoryAccess,
        PassiveSkillConfigStore store) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.passiveSkillTriggerTypeService = passiveSkillTriggerTypeService;
        this.processPassiveEffectConfigQueryDao = processPassiveEffectConfigQueryDao;
        this.passiveEffectConfigAccess = passiveEffectConfigAccess;
        this.passiveSkillConfigAccess = passiveSkillConfigAccess;
        this.store = store;
    }

    /** 由图构造后由显式装配入口注入可选编解码器。 */
    /** 装配期注入配置载荷编解码器（dao 具名入口）。 */
    public void configureCodec(ConfigPayloadCodec codec) {
        this.codec = codec;
    }

    public PassiveSkillConfig getConfig(int passiveSkillId) {
        if (passiveSkillId <= 0) {
            return null;
        }
        return store.configs().get(passiveSkillId);
    }

    public PassiveEffectConfig getPassiveEffectConfig(int passiveEffectId) {
        if (passiveEffectId <= 0) {
            return null;
        }
        return store.passiveEffectConfigs().get(passiveEffectId);
    }

    public void register(PassiveSkillConfig cfg) {
        if (cfg == null || passiveSkillConfigAccess.getPassiveSkillId(cfg) <= 0) {
            return;
        }
        Map<Integer, PassiveSkillConfig> next = new HashMap<>(store.configs());
        registerTo(cfg, next);
        store.replaceConfigs(next);
    }

    /** 把配置写入本批局部快照，日志键与公开注册入口逐字一致。 */
    private void registerTo(PassiveSkillConfig cfg, Map<Integer, PassiveSkillConfig> target) {
        target.put(passiveSkillConfigAccess.getPassiveSkillId(cfg), cfg);
        LOGGER.debug("register passiveSkillCfg: id={} triggers={}", passiveSkillConfigAccess.getPassiveSkillId(cfg),
            passiveSkillConfigAccess.getTriggerTypes(cfg));
    }

    public void unregister(int passiveSkillId) {
        if (passiveSkillId > 0) {
            Map<Integer, PassiveSkillConfig> next = new HashMap<>(store.configs());
            next.remove(passiveSkillId);
            store.replaceConfigs(next);
        }
    }

    public void registerPassiveEffect(PassiveEffectConfig cfg) {
        if (cfg == null || processPassiveEffectConfigQueryDao.queryEffectId(cfg) <= 0) {
            return;
        }
        Map<Integer, PassiveEffectConfig> next = new HashMap<>(store.passiveEffectConfigs());
        registerPassiveEffectTo(cfg, next);
        store.replacePassiveEffectConfigs(next);
    }

    /** 把被动效果配置写入本批局部快照。 */
    private void registerPassiveEffectTo(PassiveEffectConfig cfg, Map<Integer, PassiveEffectConfig> target) {
        target.put(processPassiveEffectConfigQueryDao.queryEffectId(cfg), cfg);
    }

    public void loadPassitiveSkillCfgList(CSToSS.NotifyPassitiveSkillCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, PassiveSkillConfig> nextConfigs = new HashMap<>(store.configs());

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
            registerTo(parsed, nextConfigs);
            ok++;
        }

        store.replaceConfigs(nextConfigs);

        LOGGER.info("Load PassiveSkillCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectBloodSeekCfgList(CSToSS.NotifyPassitiveEffectBloodSeekCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, PassiveEffectConfig> nextEffects = new HashMap<>(store.passiveEffectConfigs());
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
            registerPassiveEffectTo(cfg, nextEffects);
            ok++;
        }

        store.replacePassiveEffectConfigs(nextEffects);

        LOGGER.info("Load PassiveEffectBloodSeekCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectReboundCfgList(CSToSS.NotifyPassitiveEffectReboundCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, PassiveEffectConfig> nextEffects = new HashMap<>(store.passiveEffectConfigs());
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
            registerPassiveEffectTo(cfg, nextEffects);
            ok++;
        }

        store.replacePassiveEffectConfigs(nextEffects);

        LOGGER.info("Load PassiveEffectReboundCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    public void loadPassitiveEffectReliveCfgList(CSToSS.NotifyPassitiveEffectReliveCfgList msg) {
        if (msg == null) {
            return;
        }

        int ok = 0;
        int bad = 0;
        Map<Integer, PassiveEffectConfig> nextEffects = new HashMap<>(store.passiveEffectConfigs());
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
            registerPassiveEffectTo(cfg, nextEffects);
            ok++;
        }

        store.replacePassiveEffectConfigs(nextEffects);

        LOGGER.info("Load PassiveEffectReliveCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /** SPassiveSkillCfg → PassiveSkillConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private PassiveSkillConfig toPassiveSkillConfig(SPassiveSkillCfg src) {
        if (src == null || src.passiveSkillID <= 0) {
            return null;
        }

        PassiveSkillConfig cfg = battleValueFactoryAccess.passiveSkillConfig();
        passiveSkillConfigAccess.setPassiveSkillId(cfg, src.passiveSkillID);
        // 射程类型（XML 键 eEffectiveAttackWay）：SS 侧承接后供挂载过滤使用，缺省 0=ALL。
        passiveSkillConfigAccess.setRangeType(cfg, src.rangeType);
        passiveSkillConfigAccess.setConsumeCp(cfg, Math.max(0, src.useCP));
        passiveSkillConfigAccess.setConsumeMp(cfg, Math.max(0, src.useMP));
        passiveSkillConfigAccess.setConsumeHp(cfg, Math.max(0, src.useHP));
        passiveSkillConfigAccess.setCooldownMs(cfg, Math.max(0, src.cooldown));
        passiveSkillConfigAccess.setTriggerRatePermille(cfg, Math.max(0, Math.min(1000, src.triggerRate)));
        passiveSkillConfigAccess.setTriggerInterval(cfg, Math.max(1, src.triggerInterval));
        passiveSkillConfigAccess.setAffectBuilding(cfg, src.ifAffectBuilding);
        passiveSkillConfigAccess.setAffectHero(cfg, src.ifAffectHero);
        passiveSkillConfigAccess.setAffectMonster(cfg, src.ifAffectMonster);
        // XML 键 bIfRemoveWhenDie（C++ offset=304）
        passiveSkillConfigAccess.setEffectWhenDead(cfg, src.ifEffectOnDis);
        passiveSkillConfigAccess.setHasReleaseEffect(cfg, src.ifHasReleaseEffect);
        passiveSkillConfigAccess.setSendCooldown(cfg, src.ifSendColdDown);
        // XML 键 bIfHasStartEffect（C++ offset=3828）：旧 offset 解析没有读这个字段，本次补齐。
        // 已核对：C++ SSPassiveSkill.cpp:301（OnAdd → AddChildSightObject）与
        // :313（OnRemove → RemoveChildSightObject）使用该字段，
        // Java 消费端为被动挂载/卸载时的 ChildSightObject 通知。
        passiveSkillConfigAccess.setHasStartEffect(cfg, src.ifHasStartEffect);

        // ePassiveSkillTargetType（C++ offset=300）
        if (src.passiveSkillTargetType == 2) {
            passiveSkillConfigAccess.setTargetType(cfg, PassiveSkillTargetType.TRIGGER);
        } else if (src.passiveSkillTargetType == 3) {
            passiveSkillConfigAccess.setTargetType(cfg, PassiveSkillTargetType.BOTH);
        } else {
            passiveSkillConfigAccess.setTargetType(cfg, PassiveSkillTargetType.SELF);
        }

        // lePassiveSkillTriggerType[64]
        int[] triggerCodes = src.triggerType != null ? src.triggerType : new int[0];
        for (int i = 0; i < triggerCodes.length && i < PassiveConsts.C_MAX_TRIGGER; i++) {
            PassiveSkillTriggerType t = passiveSkillTriggerTypeService.fromCode(triggerCodes[i]);
            if (t != null && t != PassiveSkillTriggerType.NONE && t != PassiveSkillTriggerType.MAX) {
                passiveSkillConfigAccess.addTriggerType(cfg, t);
            }
        }

        // asStartSkillModelList / asEndSkillModelList / asSkillModelList（三组事件串，各 16 槽）
        passiveSkillConfigAccess.setStartNextEffectIds(cfg, toNextEffectIds(src.startSkillModelList));
        passiveSkillConfigAccess.setEndNextEffectIds(cfg, toNextEffectIds(src.endSkillModelList));
        passiveSkillConfigAccess.setTriggerNextEffectIds(cfg, toNextEffectIds(src.skillModelList));

        // PassitiveEventID：被动效果 id 列表
        List<PassiveEffectConfig> effects = new ArrayList<>();
        int[] effectIds = src.passitiveEffectList != null ? src.passitiveEffectList : new int[0];
        for (int peid : effectIds) {
            if (peid <= 0) {
                continue;
            }
            PassiveEffectConfig ec = store.passiveEffectConfigs().get(peid);
            if (ec == null) {
                // 尽量不打断：先忽略（等待后续 cfg list 到齐）
                continue;
            }
            effects.add(ec);
        }
        passiveSkillConfigAccess.setPassiveEffects(cfg, effects);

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

        PassiveEffectConfig cfg = battleValueFactoryAccess.passiveEffectConfig();
        processPassiveEffectConfigQueryDao.updateEffectId(cfg, src.passitiveEffectID);
        processPassiveEffectConfigQueryDao.updateType(cfg, type);
        processPassiveEffectConfigQueryDao.updateBase(cfg, src.baseValue);
        // XML 键 n32HarmRate / n32TargetLifeRate / n32SelfLifeRate
        passiveEffectConfigAccess.setPercentPermille(cfg, src.percent);
        passiveEffectConfigAccess.setTargetMaxHpPercentPermille(cfg, src.targetHealthPercent);
        passiveEffectConfigAccess.setSelfMaxHpPercentPermille(cfg, src.selfHealthPercent);
        return cfg;
    }

    /** SPassiveEffectCfg → PassiveEffectConfig（relive：id + 等待时间 + HP/MP 双组基数与千分比） */
    private PassiveEffectConfig toReliveEffectConfig(SPassiveEffectCfg src) {
        if (src == null || src.passitiveEffectID <= 0) {
            return null;
        }

        PassiveEffectConfig cfg = battleValueFactoryAccess.passiveEffectConfig();
        processPassiveEffectConfigQueryDao.updateEffectId(cfg, src.passitiveEffectID);
        processPassiveEffectConfigQueryDao.updateType(cfg, PassiveEffectType.RELIVE);
        passiveEffectConfigAccess.setWaitMillis(cfg, src.waitMilSec);
        passiveEffectConfigAccess.setHpBase(cfg, src.baseHP);
        passiveEffectConfigAccess.setHpPercentPermille(cfg, src.percentHP);
        passiveEffectConfigAccess.setMpBase(cfg, src.baseMP);
        passiveEffectConfigAccess.setMpPercentPermille(cfg, src.percentMP);
        return cfg;
    }

    /**
     * 仅用于单测/离线环境。
     */
    public void clearAll() {
        store.replaceConfigs(new HashMap<>());
        store.replacePassiveEffectConfigs(new HashMap<>());
    }
}
