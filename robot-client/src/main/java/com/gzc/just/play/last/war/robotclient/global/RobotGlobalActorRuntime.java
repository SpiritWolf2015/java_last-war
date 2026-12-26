package com.gzc.just.play.last.war.robotclient.global;

import java.util.function.LongConsumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalInbox;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.actor.TickCountQueryCommand;

/**
 * 机器人客户端进程全局 actor：复用 common 通用骨架，线程名为 vt-robot-global-actor-。
 *
 * <p>对齐 C++ Robot 的单主线程时间驱动 {@code while(true){ pNetMgr->Update();
 * gRobotMgr->Update(curTime, delta); Sleep(1); }} 主循环（design D7.1 / D7.3 判定 2）：
 * 这是首个配置 tick 节拍的服，按 {@value #RobotActorConsts.TICK_INTERVAL_MILLIS} ms 触发探针。
 * 探针仅计数，SHALL NOT 接管任何现有 executor、SHALL NOT 持有业务状态；三类执行器
 * （定时调度器 / 重连 / 每机器人 5s 心跳循环）已收敛为全局 actor 的 tick 驱动，
 * 由本类承载 `registerPeriodicTask` 时间判断，SHALL NOT 回添独立执行器。
 * 继承基类的 {@code ProcessController} 层次契约；本类由图入口构造并持有，
 * SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class RobotGlobalActorRuntime extends ProcessGlobalActorRuntime implements RobotCommandSink {

    private final RobotGlobalTickProbe tickProbe;

    /** 以默认输入箱与 50ms 节拍构造全局 actor。 */
    public RobotGlobalActorRuntime() {
        this(new RobotGlobalTickProbe());
    }

    private RobotGlobalActorRuntime(RobotGlobalTickProbe tickProbe) {
        super("robot-global-actor", new ProcessGlobalInbox(), RobotActorConsts.TICK_INTERVAL_MILLIS, tickProbe);
        this.tickProbe = tickProbe;
    }

    /**
     * 投递节拍探针累计触发次数查询命令，由 owner 线程发布不可变快照。
     *
     * @param observer 接收 tick 计数的观察者
     * @return 命令成功入队返回 true
     */
    public boolean submitTickCountQuery(LongConsumer observer) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：进程全局 actor → 只读快照查询命令
        return submit(ThreadDispatchRoute.PROCESS_TO_IO, new TickCountQueryCommand(tickProbe, observer));
    }

    /**
     * 注册一个按固定间隔触发的定时任务，由全局 actor 的 tick 在 owner 线程内按时间判断触发。
     *
     * @param intervalMillis 触发间隔（毫秒），必须大于 0
     * @param task 在 actor 线程内执行的具名任务
     */
    @Override
    public void registerPeriodicTask(long intervalMillis, Runnable task) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：启动线程 → 进程全局 actor
        submit(ThreadDispatchRoute.PROCESS_TO_IO,
            new RegisterPeriodicTaskCommand(tickProbe, intervalMillis, task));
    }

    /** 查询已注册的定时任务数量。 */
    public int getPeriodicTaskCount() {
        return tickProbe.getPeriodicTaskCount();
    }
}
