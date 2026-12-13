package com.gzc.just.play.last.war.sceneserver.ai.robot;

/** RobotAiConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class RobotAiConsts {

    /** 对齐 C++ `ERobotAIType::eRobotAIType_Match`。 */
    public static final int AI_TYPE_MATCH = 2;
    /** 回家判定半径平方。 */
    public static final double HOME_RANGE2 = 500.0 * 500.0;
    /** 路径节点到达距离平方。 */
    public static final double PATH_NODE_REACH_DIST2 = 300.0 * 300.0;
    /** 默认扫描半径因子。 */
    public static final int DEFAULT_SCAN_RADIUS_FACTOR = 20;
    /** 敌方英雄目标类型。 */
    public static final int ENEMY_HERO_TARGET_TYPE = 2;
    /** 撤退血量阈值。 */
    public static final int RETREAT_HP_THRESHOLD = 30;

    private RobotAiConsts() {
    }
}
