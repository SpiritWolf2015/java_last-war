package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

/** UnitConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class UnitConsts {

    /** 对齐 C++ FindDynamicBlock 的“远距离不计入动态阻挡”策略。 */
    public static final double DYNAMIC_BLOCK_NEAR_RANGE = 500.0;

    /** 当前 Java 侧尚无单位碰撞半径配置，先用常量近似（与 MoveTar 侧保持一致）。 */
    public static final double DEFAULT_UNIT_RADIUS = 0.40;

    private UnitConsts() {
    }
}
