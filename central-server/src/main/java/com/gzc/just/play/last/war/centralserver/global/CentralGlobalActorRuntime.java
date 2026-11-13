package com.gzc.just.play.last.war.centralserver.global;

import java.util.concurrent.atomic.AtomicLong;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalInbox;

/**
 * 中心服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-central-global-actor-。
 *
 * <p>对齐 C++ CentralServer 的单主线程 {@code CCSKernel::MainLoop()}：每 tick
 * {@code INetSessionMgr::Update()} + {@code OnHeartBeatImmediately()} +
 * {@code m_BattleTimer.Run()} + {@code Sleep(1)}（design D7.1）。
 * 这里的 {@value #TICK_INTERVAL_MILLIS} ms 是**主循环驱动时钟**，只用于驱动按时间判断的
 * 定时任务，SHALL NOT 与 C++ {@code c_matcherDelay = 100} 的匹配节拍混淆，
 * SHALL NOT 据此把 {@code matchMgr.update()} 从 1000ms 改成 100ms
 * （批次 8.2c-6 裁定①：保持现有节拍语义，10 倍偏差另开 change）。
 * 本轮 tick 探针仅计数，SHALL NOT 接管任何现有调度器、SHALL NOT 持有业务状态；
 * 6 个调度器收敛留 8.2c-6b / 6c。继承基类的 {@code ProcessController} 层次契约；
 * 本类由图入口构造并持有，SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class CentralGlobalActorRuntime extends ProcessGlobalActorRuntime {

    /** 主循环驱动时钟间隔（毫秒）；业务定时任务触发间隔由 6b 按裁定①单独判断。 */
    public static final long TICK_INTERVAL_MILLIS = 50L;

    private final AtomicLong tickCount;

    /** 以默认输入箱与 50ms 驱动时钟构造全局 actor。 */
    public CentralGlobalActorRuntime() {
        this(new AtomicLong());
    }

    private CentralGlobalActorRuntime(AtomicLong tickCount) {
        super("central-global-actor", new ProcessGlobalInbox(), TICK_INTERVAL_MILLIS, now -> {
            tickCount.incrementAndGet();
        });
        this.tickCount = tickCount;
    }

    /**
     * 查询驱动时钟探针累计触发次数。
     *
     * @return 自启动以来 tick 触发次数
     */
    public long getTickCount() {
        return tickCount.get();
    }
}
