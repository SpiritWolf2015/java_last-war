package com.gzc.just.play.last.war.sceneserver.sight.object;

/** SightObjectConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class SightObjectConsts {

    /**
     * 对齐 C++ `CSSGameUnit::GetLightDistance()`（`SceneServer/SSBattleMgr/SSGameUnit.h:154`）：
     * 所有单位（英雄 / 士兵 / 建筑 / 野怪）共用 3000 世界单位，硬编码、无配置来源。
     *
     * 注：早期这里是 35 / 200，其中 200 疑似误读了 `SSightTool.h:20` 的 `c_SightCellSize`（已废弃的
     * 格子化视野，全库无调用点）。map1001 的世界尺寸是 30000 x 20000，200 连一个建筑都罩不住。
     */
    public static final double DEFAULT_SIGHT_RANGE = 3000.0;

    public static final double MAX_SIGHT_RANGE = 3000.0;

    private SightObjectConsts() {
    }
}
