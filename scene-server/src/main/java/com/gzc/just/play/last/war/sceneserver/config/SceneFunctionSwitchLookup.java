package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 场景功能开关只读查询窄接口：由进程级 {@link SceneFunctionSwitchManager} 承接，
 * 供战斗内刷新系统持有，避免直接引用进程级管理器实现类型。
 */
public interface SceneFunctionSwitchLookup {

    /** 野怪刷新开关是否开启。 */
    boolean isMonsterEnabled();

    /** 祭坛刷新开关是否开启。 */
    boolean isAltarEnabled();

    /** 士兵刷新开关是否开启。 */
    boolean isSolderEnabled();
}
