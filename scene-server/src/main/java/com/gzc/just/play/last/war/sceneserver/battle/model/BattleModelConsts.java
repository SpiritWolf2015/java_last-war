package com.gzc.just.play.last.war.sceneserver.battle.model;

/** BattleModelConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class BattleModelConsts {

    /** 寻路失败节流窗口（毫秒）。 */
    public static final long PATHFIND_FAIL_THROTTLE_MS = 150;

    /** waypoint 认为到达的距离阈值（平方），用于推进到下一个路径点。 */
    public static final double PATH_WAYPOINT_REACH_DIST2 = 0.25;
    /** 进入战斗结果：成功码。 */
    public static final int ERR_OK = 0;

    private BattleModelConsts() {
    }
}
