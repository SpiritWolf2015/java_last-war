package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 单位配置查询窄接口：由进程级 {@link UnitConfigManager} 承接，
 * 供跨契约族持有者按英雄类型查询技能槽，避免直接引用进程级管理器实现类型。
 */
public interface UnitConfigLookup {

    /** 返回指定英雄类型的技能槽列表。 */
    int[] getHeroSkillList(int heroTypeId);
}
