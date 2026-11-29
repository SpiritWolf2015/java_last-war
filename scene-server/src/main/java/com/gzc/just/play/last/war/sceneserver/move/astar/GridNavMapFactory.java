package com.gzc.just.play.last.war.sceneserver.move.astar;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 兜底导航网格工厂（service 层实例类）。
 *
 * <p>承接 {@link GridNavMap} 迁出的默认地图构造，使四层实现类不再持有静态工厂方法。
 */
public class GridNavMapFactory implements InBattleService {

    /**
     * 构造无静态阻挡的兜底网格。
     *
     * @return 越界仍视为阻挡、但不包含地形阻挡的兜底网格
     */
    public GridNavMap createDefaultBattleMap() {
        return new GridNavMap(0.0, 0.0, AStarConsts.FALLBACK_CELL_SIZE,
            AStarConsts.FALLBACK_CELL_NUM_X, AStarConsts.FALLBACK_CELL_NUM_Z, null, null);
    }
}
