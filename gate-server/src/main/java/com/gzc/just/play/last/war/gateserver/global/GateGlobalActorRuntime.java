package com.gzc.just.play.last.war.gateserver.global;

import java.util.concurrent.atomic.AtomicLong;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalInbox;

/**
 * 网关服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-gate-global-actor-。
 *
 * <p>对齐 C++ GateServer 的单主线程 {@code CGSKernel::MainLoop()}：{@code tHeartPack = 100}
 * 每 {@value #TICK_INTERVAL_MILLIS} ms 触发一次全局 {@code OnHeartBeat}
 * （CheckCSConnect / CheckSSConnect / ChechUserToken / ReportGsInfo），design D7.1 / D7.3 判定 2。
 * 这是**全局**心跳节拍，SHALL NOT 与 scene 的每战斗 100ms 混淆。
 * 本轮 tick 探针仅计数，SHALL NOT 接管任何基础设施线程、SHALL NOT 持有业务状态；
 * 四项 OnHeartBeat 语义收敛留后续子批。继承基类的 {@code ProcessController} 层次契约；
 * 本类由图入口构造并持有，SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class GateGlobalActorRuntime extends ProcessGlobalActorRuntime {

    /** 全局心跳节拍间隔（毫秒），对齐 C++ GateServer tHeartPack = 100。 */
    public static final long TICK_INTERVAL_MILLIS = 100L;

    private final AtomicLong tickCount;

    /** 以默认输入箱与 100ms 全局心跳节拍构造全局 actor。 */
    public GateGlobalActorRuntime() {
        this(new AtomicLong());
    }

    private GateGlobalActorRuntime(AtomicLong tickCount) {
        super("gate-global-actor", new ProcessGlobalInbox(), TICK_INTERVAL_MILLIS, now -> {
            tickCount.incrementAndGet();
        });
        this.tickCount = tickCount;
    }

    /**
     * 查询全局心跳探针累计触发次数。
     *
     * @return 自启动以来 tick 触发次数
     */
    public long getTickCount() {
        return tickCount.get();
    }
}
