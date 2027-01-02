package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 技能配置查询窄接口：由进程级 {@link SkillConfigManager} 承接，
 * 供跨契约族持有者按 skillId 查询，避免直接引用进程级配置管理器实现类型。
 */
public interface SkillConfigLookup {

    /** 按技能 ID 返回技能配置，未配置时返回 null。 */
    SkillConfig getSkillConfig(int skillId);
}
