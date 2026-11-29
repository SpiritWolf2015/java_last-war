package com.gzc.just.play.last.war.centralserver.global;

/** CentralActorConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class CentralActorConsts {

    /** 主循环驱动时钟间隔（毫秒）；业务定时任务触发间隔由注册处按裁定①单独判断。 */
    public static final long TICK_INTERVAL_MILLIS = 50L;

    private CentralActorConsts() {
    }
}
