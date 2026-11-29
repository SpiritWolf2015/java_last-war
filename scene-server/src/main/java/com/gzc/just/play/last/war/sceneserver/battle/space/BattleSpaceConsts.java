package com.gzc.just.play.last.war.sceneserver.battle.space;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.UnitConsts;

/** BattleSpaceConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class BattleSpaceConsts {

    /** 动态碰撞默认半径（fallback）。 */
    public static final double DEFAULT_UNIT_RADIUS = UnitConsts.DEFAULT_UNIT_RADIUS;

    /** 对齐 C++ FindDynamicBlock 的“远距离不计入动态阻挡”策略。 */
    public static final double DYNAMIC_BLOCK_NEAR_RANGE = 500.0;

    private BattleSpaceConsts() {
    }
}
