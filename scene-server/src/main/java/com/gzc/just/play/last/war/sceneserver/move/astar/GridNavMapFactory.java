package com.gzc.just.play.last.war.sceneserver.move.astar;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 兜底导航网格工厂（service 层实例类）。
 *
 * <p>承接 {@link GridNavMap} 迁出的默认地图构造，使四层实现类不再持有静态工厂方法。
 *
 * <p>无状态且发布后只读，作为跨契约族注入目标 SHALL 保持 final 类、无字段与无写入方法。
 */
public final class GridNavMapFactory implements ProcessService {

    /** 由编译期图构造，承接默认网格的具名工厂入口。 */
    @Inject
    public GridNavMapFactory() {
    }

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
