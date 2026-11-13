package com.gzc.just.play.last.war.robotclient.global;

import java.util.concurrent.atomic.AtomicLong;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalInbox;

/**
 * 机器人客户端进程全局 actor：复用 common 通用骨架，线程名为 vt-robot-global-actor-。
 *
 * <p>对齐 C++ Robot 的单主线程时间驱动 {@code while(true){ pNetMgr->Update();
 * gRobotMgr->Update(curTime, delta); Sleep(1); }} 主循环（design D7.1 / D7.3 判定 2）：
 * 这是首个配置 tick 节拍的服，按 {@value #TICK_INTERVAL_MILLIS} ms 触发探针。
 * 探针仅计数，SHALL NOT 接管任何现有 executor、SHALL NOT 持有业务状态；三类执行器
 * （定时调度器 / 重连 / 每机器人 5s 心跳循环）按裁定的收敛改写留后续子批。
 * 继承基类的 {@code ProcessController} 层次契约；本类由图入口构造并持有，
 * SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class RobotGlobalActorRuntime extends ProcessGlobalActorRuntime {

    /** 机器人主循环节拍间隔（毫秒），对齐 C++ 时间驱动 Update 的合理节拍。 */
    public static final long TICK_INTERVAL_MILLIS = 50L;

    private final AtomicLong tickCount;

    /** 以默认输入箱与 50ms 节拍构造全局 actor。 */
    public RobotGlobalActorRuntime() {
        this(new AtomicLong());
    }

    private RobotGlobalActorRuntime(AtomicLong tickCount) {
        super("robot-global-actor", new ProcessGlobalInbox(), TICK_INTERVAL_MILLIS, now -> {
            tickCount.incrementAndGet();
        });
        this.tickCount = tickCount;
    }

    /**
     * 查询节拍探针累计触发次数。
     *
     * @return 自启动以来 tick 触发次数
     */
    public long getTickCount() {
        return tickCount.get();
    }
}
