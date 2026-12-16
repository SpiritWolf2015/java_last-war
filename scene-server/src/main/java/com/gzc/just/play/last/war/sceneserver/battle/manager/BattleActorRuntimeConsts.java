package com.gzc.just.play.last.war.sceneserver.battle.manager;

/**
 * 每战斗 actor 线程的节拍与队列上限常量。
 *
 * <p>按四层卫生 J1 从 {@link BattleActorRuntime} 迁出，集中到本模块的 {@code XxxConsts} 顶层类。
 */
public final class BattleActorRuntimeConsts {

    /** tick 间隔（毫秒），20Hz。 */
    public static final long TICK_INTERVAL_MS = 50L;

    /** 心跳间隔（毫秒）。 */
    public static final long HEARTBEAT_INTERVAL_MS = 100L;

    /** 每 tick 最多处理的消息数。 */
    public static final int MAX_MESSAGES_PER_TICK = 256;

    /** 每 tick 最多处理的命令数。 */
    public static final int MAX_COMMANDS_PER_TICK = 1024;

    private BattleActorRuntimeConsts() {
    }
}
