package com.gzc.just.play.last.war.gateserver.global;

import java.util.function.LongConsumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalInbox;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.actor.TickCountQueryCommand;

/**
 * 网关服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-gate-global-actor-。
 *
 * <p>对齐 C++ GateServer 的单主线程 {@code CGSKernel::MainLoop()}：{@code tHeartPack = 100}
 * 每 {@value #GateActorConsts.TICK_INTERVAL_MILLIS} ms 触发一次全局 {@code OnHeartBeat}
 * （CheckCSConnect / CheckSSConnect / ChechUserToken / ReportGsInfo），design D7.1 / D7.3 判定 2。
 * 这是**全局**心跳节拍，SHALL NOT 与 scene 的每战斗 100ms 混淆。
 * 本轮 tick 探针仅计数，SHALL NOT 接管任何基础设施线程、SHALL NOT 持有业务状态；
 * 四项 OnHeartBeat 语义收敛留后续子批。继承基类的 {@code ProcessController} 层次契约；
 * 本类由图入口构造并持有，SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class GateGlobalActorRuntime extends ProcessGlobalActorRuntime {

    private final GateGlobalTickProbe tickProbe;

    /** 以默认输入箱与 100ms 全局心跳节拍构造全局 actor。 */
    public GateGlobalActorRuntime() {
        this(new GateGlobalTickProbe());
    }

    private GateGlobalActorRuntime(GateGlobalTickProbe tickProbe) {
        super("gate-global-actor", new ProcessGlobalInbox(), GateActorConsts.TICK_INTERVAL_MILLIS, tickProbe);
        this.tickProbe = tickProbe;
    }

    /**
     * 投递全局心跳探针累计触发次数查询命令，由 owner 线程发布不可变快照。
     *
     * @param observer 接收 tick 计数的观察者
     * @return 命令成功入队返回 true
     */
    public boolean submitTickCountQuery(LongConsumer observer) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：进程全局 actor → 只读快照查询命令
        return submit(ThreadDispatchRoute.PROCESS_TO_IO, new TickCountQueryCommand(tickProbe, observer));
    }
}
