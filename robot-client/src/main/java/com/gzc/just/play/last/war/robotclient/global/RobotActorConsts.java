package com.gzc.just.play.last.war.robotclient.global;

/** RobotActorConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class RobotActorConsts {

    /** 机器人主循环节拍间隔（毫秒），对齐 C++ 时间驱动 Update 的合理节拍。 */
    public static final long TICK_INTERVAL_MILLIS = 50L;

    private RobotActorConsts() {
    }
}
