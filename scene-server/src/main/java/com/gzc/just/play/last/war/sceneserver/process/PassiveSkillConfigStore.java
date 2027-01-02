package com.gzc.just.play.last.war.sceneserver.process;

import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动技能 / 被动效果配置表的具名存储窄接口（无契约）：
 * 由编译期图按进程级单例提供，承接 {@link PassiveSkillConfigManager} 的
 * copy-on-write 配置表访问，SHALL NOT 在三族契约类的字段中直接暴露异族 pojo 容器。
 */
public interface PassiveSkillConfigStore {

    /** 返回被动技能配置表当前视图。 */
    Map<Integer, PassiveSkillConfig> configs();

    /** 以新副本替换被动技能配置表。 */
    void replaceConfigs(Map<Integer, PassiveSkillConfig> next);

    /** 返回被动效果配置表当前视图。 */
    Map<Integer, PassiveEffectConfig> passiveEffectConfigs();

    /** 以新副本替换被动效果配置表。 */
    void replacePassiveEffectConfigs(Map<Integer, PassiveEffectConfig> next);
}
