package com.gzc.just.play.last.war.sceneserver.process;

import java.util.HashMap;
import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动技能 / 被动效果配置表存储实现（无三族契约的装配期存储对象）：
 * 由装配模块构造并注入 {@link PassiveSkillConfigManager}，
 * 只承接 copy-on-write 的表替换，owner 线程归属与调用方一致。
 */
public final class PassiveSkillConfigStoreImpl implements PassiveSkillConfigStore {

    private Map<Integer, PassiveSkillConfig> configs = new HashMap<>();

    private Map<Integer, PassiveEffectConfig> passiveEffectConfigs = new HashMap<>();

    @Override
    public Map<Integer, PassiveSkillConfig> configs() {
        return configs;
    }

    @Override
    public void replaceConfigs(Map<Integer, PassiveSkillConfig> next) {
        this.configs = next;
    }

    @Override
    public Map<Integer, PassiveEffectConfig> passiveEffectConfigs() {
        return passiveEffectConfigs;
    }

    @Override
    public void replacePassiveEffectConfigs(Map<Integer, PassiveEffectConfig> next) {
        this.passiveEffectConfigs = next;
    }
}
