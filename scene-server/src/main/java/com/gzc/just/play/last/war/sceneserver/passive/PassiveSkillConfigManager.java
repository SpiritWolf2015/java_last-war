package com.gzc.just.play.last.war.sceneserver.passive;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 被动技能配置管理器（最小闭环）。
 * <p>
 * 说明：当前版本先提供“内存注册”的能力，后续可对齐 C++ 通过 CS 下发配置表。
 */
public class PassiveSkillConfigManager {

    private static final Logger log = LoggerFactory.getLogger(PassiveSkillConfigManager.class);

    private static final PassiveSkillConfigManager INSTANCE = new PassiveSkillConfigManager();

    public static PassiveSkillConfigManager getInstance() {
        return INSTANCE;
    }

    private final Map<Integer, PassiveSkillConfig> configs = new ConcurrentHashMap<>();

    public PassiveSkillConfig getConfig(int passiveSkillId) {
        if (passiveSkillId <= 0) {
            return null;
        }
        return configs.get(passiveSkillId);
    }

    public void register(PassiveSkillConfig cfg) {
        if (cfg == null || cfg.getPassiveSkillId() <= 0) {
            return;
        }
        configs.put(cfg.getPassiveSkillId(), cfg);
        log.debug("register passiveSkillCfg: id={} triggers={}", cfg.getPassiveSkillId(), cfg.getTriggerTypes());
    }

    /**
     * 仅用于单测/离线环境。
     */
    public void clearAll() {
        configs.clear();
    }
}
