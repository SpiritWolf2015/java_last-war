package com.gzc.just.play.last.war.centralserver.global;

import java.util.function.LongConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalInbox;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.actor.TickCountQueryCommand;

/**
 * 中心服务器进程全局 actor：复用 common 通用骨架，线程名为 vt-central-global-actor-。
 *
 * <p>对齐 C++ CentralServer 的单主线程 {@code CCSKernel::MainLoop()}：每 tick
 * {@code INetSessionMgr::Update()} + {@code OnHeartBeatImmediately()} +
 * {@code m_BattleTimer.Run()} + {@code Sleep(1)}（design D7.1）。
 * 这里的 {@value #CentralActorConsts.TICK_INTERVAL_MILLIS} ms 是**主循环驱动时钟**，只用于驱动按时间判断的
 * 定时任务，SHALL NOT 与 C++ {@code c_matcherDelay = 100} 的匹配节拍混淆，
 * SHALL NOT 据此把 {@code matchMgr.update()} 从 1000ms 改成 100ms
 * （批次 8.2c-6 裁定①：保持现有节拍语义，10 倍偏差另开 change）。
 *
 * <p>批次 8.2c-6b 起由本类统一承载定时调度器：图入口在 {@link #start()} 之前调用
 * {@link #registerPeriodicTask(long, Runnable)} 注册按固定间隔触发的任务，
 * tick 回调在 actor 线程内按 {@code now >= nextTriggerAt} 判断触发（对齐原
 * {@code scheduleAtFixedRate} / {@code scheduleWithFixedDelay} 的 {@code initialDelay=0}），
 * 各任务触发间隔由注册处按裁定①保持 1000 / 2000 / 60000ms 不变。
 * 继承基类的 {@code ProcessController} 层次契约；本类由图入口构造并持有，
 * SHALL NOT 交给 Spring 容器扫描，SHALL NOT 引入 actor 池。
 */
public class CentralGlobalActorRuntime extends ProcessGlobalActorRuntime {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralGlobalActorRuntime.class);

    private final TickState state;

    /** 以默认输入箱与 50ms 驱动时钟构造全局 actor。 */
    public CentralGlobalActorRuntime() {
        this(new TickState());
    }

    private CentralGlobalActorRuntime(TickState state) {
        super("central-global-actor", new ProcessGlobalInbox(), CentralActorConsts.TICK_INTERVAL_MILLIS,
            new CentralTickAction(state));
        this.state = state;
    }

    /**
     * 注册一个按固定间隔触发的定时任务，由 50ms 驱动时钟在 actor 线程内按时间判断触发。
     *
     * <p>首次 tick 立即触发（对齐原 {@code initialDelay=0}），此后按
     * {@code intervalMillis} 固定间隔触发；注册 SHALL 在 {@link #start()} 之前完成。
     * 单个任务抛出异常只记录业务日志，SHALL NOT 影响其它任务或终止主循环。
     *
     * @param intervalMillis 触发间隔（毫秒），必须大于 0；按裁定①保持现有业务间隔值
     * @param task 在 actor 线程内执行的任务
     */
    public void registerPeriodicTask(long intervalMillis, Runnable task) {
        state.register(intervalMillis, task);
    }

    /**
     * 投递驱动时钟探针累计触发次数查询命令，由 owner 线程发布不可变快照。
     *
     * @param observer 接收 tick 计数的观察者
     * @return 命令成功入队返回 true
     */
    public boolean submitTickCountQuery(LongConsumer observer) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：进程全局 actor → 只读快照查询命令
        return submit(ThreadDispatchRoute.PROCESS_TO_IO, new TickCountQueryCommand(state, observer));
    }

    /**
     * 查询已注册的定时任务数量。
     *
     * @return 定时任务数量
     */
    public int getPeriodicTaskCount() {
        return state.getPeriodicTaskCount();
    }
}
