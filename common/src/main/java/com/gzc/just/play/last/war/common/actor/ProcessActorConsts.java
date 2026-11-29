package com.gzc.just.play.last.war.common.actor;

/** ProcessActorConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class ProcessActorConsts {

    /** 无 tick 时的命令轮询超时，同时保证 shutdown 能被及时观察到。 */
    public static final long POLL_TIMEOUT_MILLIS = 50L;

    public static final long SHUTDOWN_AWAIT_MILLIS = 2000L;

    public static final int MAX_COMMANDS_PER_FRAME = 1024;

    /** 默认队列容量。 */
    public static final int DEFAULT_CAPACITY = 4096;

    private ProcessActorConsts() {
    }
}
