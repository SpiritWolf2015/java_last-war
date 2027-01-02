package com.gzc.just.play.last.war.sceneserver.move.astar;

/**
 * 导航地图只读查询窄接口：由进程级 {@link NavMapManager} 承接，
 * 供战斗内对象持有，避免直接引用进程级管理器实现类型。
 */
public interface NavMapLookup {

    /** 按地图 ID 返回导航网格，缺失时返回默认地图。 */
    GridNavMap getNavMap(Integer mapId);
}
