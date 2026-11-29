package com.gzc.just.play.last.war.sceneserver.move;

import com.gzc.just.play.last.war.sceneserver.move.astar.AStarConsts;

/** MoveConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class MoveConsts {

    // 地图边界：与导航地图兜底范围保持一致（C++ 地图是 cell=100、300x200 格）。
    // 早先写死成 [0,2000] 会把 SS_HeroBirthConfig 的泉水出生点判成界外并 clamp 回边界。
    public static final float MAP_MIN_X = (float) AStarConsts.FALLBACK_ORIGIN_X;

    public static final float MAP_MAX_X = (float) AStarConsts.FALLBACK_WORLD_MAX_X;

    public static final float MAP_MIN_Z = (float) AStarConsts.FALLBACK_ORIGIN_Z;

    public static final float MAP_MAX_Z = (float) AStarConsts.FALLBACK_WORLD_MAX_Z;

    private MoveConsts() {
    }
}
