package com.gzc.just.play.last.war.gateserver.global;

/** GateActorConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class GateActorConsts {

    /** 全局心跳节拍间隔（毫秒），对齐 C++ GateServer tHeartPack = 100。 */
    public static final long TICK_INTERVAL_MILLIS = 100L;

    private GateActorConsts() {
    }
}
