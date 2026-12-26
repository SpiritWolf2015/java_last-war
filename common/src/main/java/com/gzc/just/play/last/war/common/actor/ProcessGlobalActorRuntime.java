package com.gzc.just.play.last.war.common.actor;

import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

/**
 * 进程全局 actor 运行时基类：单条虚拟线程串行执行跨线程命令，并支持逐服可配的 tick 节拍。
 *
 * <p>各服 C++ 原型是单主线程 {@code while(true){ Update(); Sleep(1); }} 主循环，心跳语义逐服不同
 * （见 design D7.1 / D7.3）：{@code tickIntervalMillis} 与 {@code tickAction} 成对提供时按间隔
 * 在 actor 线程内执行心跳；未提供时退化为纯命令队列，行为与既有 scene 骨架一致。
 * SHALL NOT 引入 actor 池或 per-battle actor；外部线程只经
 * {@link #submit(ProcessGlobalCommand)} 投递命令，SHALL NOT 持有进程级状态引用。
 */
public class ProcessGlobalActorRuntime implements ProcessController {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProcessGlobalActorRuntime.class);

    private final String threadName;

    private final ProcessGlobalInbox inbox;

    private final long tickIntervalMillis;

    private final LongConsumer tickAction;

    private final AtomicBoolean running = new AtomicBoolean(false);

    private final AtomicBoolean started = new AtomicBoolean(false);

    private final ThreadRouteValidator routeValidator = new ThreadRouteValidator();

    private ExecutorService executor;

    /**
     * 以默认输入箱、无 tick 节拍构造运行时。
     *
     * @param threadName 虚拟线程业务语义名前缀
     */
    public ProcessGlobalActorRuntime(String threadName) {
        this(threadName, new ProcessGlobalInbox(), 0L, null);
    }

    /**
     * 以指定输入箱、无 tick 节拍构造运行时。
     *
     * @param threadName 虚拟线程业务语义名前缀
     * @param inbox 全局命令输入箱
     */
    public ProcessGlobalActorRuntime(String threadName, ProcessGlobalInbox inbox) {
        this(threadName, inbox, 0L, null);
    }

    /**
     * 以逐服可配的 tick 节拍构造运行时。
     *
     * @param threadName 虚拟线程业务语义名前缀
     * @param inbox 全局命令输入箱
     * @param tickIntervalMillis tick 间隔（毫秒），与 tickAction 必须成对提供且大于 0
     * @param tickAction 在 actor 线程内执行的心跳回调，入参为当前毫秒时间戳
     */
    public ProcessGlobalActorRuntime(String threadName, ProcessGlobalInbox inbox,
        long tickIntervalMillis, LongConsumer tickAction) {
        this.threadName = Objects.requireNonNull(threadName, "threadName");
        this.inbox = Objects.requireNonNull(inbox, "inbox");
        if ((tickAction == null) != (tickIntervalMillis <= 0L)) {
            throw new IllegalArgumentException("tickIntervalMillis and tickAction SHALL be paired");
        }
        this.tickIntervalMillis = tickIntervalMillis;
        this.tickAction = tickAction;
    }

    /**
     * 启动全局 actor 线程。
     *
     * @return 首次启动返回 true；重复启动返回 false
     */
    public boolean start() {
        if (!started.compareAndSet(false, true)) {
            LOGGER.warn("Global actor runtime already started: {}", threadName);
            return false;
        }
        executor = VirtualExecutors.newVirtualPerTaskExecutor(threadName);
        running.set(true);
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：进程全局 actor → 虚拟线程执行器（I/O 边界）
        executor.submit(new GlobalActorLoopTask(this));
        LOGGER.info("Started global actor loop, thread name prefix: vt-{}-", threadName);
        return true;
    }

    /**
     * 投递一条全局命令。
     *
     * @param command 待执行命令
     * @return 成功入队返回 true；未运行、命令为空或队列已满返回 false
     */
    public boolean submit(ProcessGlobalCommand command) {
        if (command == null) {
            return false;
        }
        if (!running.get()) {
            LOGGER.warn("Global actor is not running, ignoring command: {}", threadName);
            return false;
        }
        boolean accepted = inbox.offer(command);
        if (!accepted) {
            LOGGER.error("Global actor command queue is full, command rejected: {}", threadName);
        }
        return accepted;
    }

    /**
     * 声明通信方向后投递一条全局命令（旧重载保留至全部投递点迁移完成）。
     *
     * @param route 跨线程投递方向
     * @param command 待执行命令
     * @return 成功入队返回 true；方向未声明或旧重载拒绝时返回 false
     */
    public boolean submit(ThreadDispatchRoute route, ProcessGlobalCommand command) {
        if (!routeValidator.isDeclared(route)) {
            LOGGER.warn("Dispatch route is not declared, command rejected: {}", threadName);
            return false;
        }
        return submit(command);
    }

    void runLoop() {
        LOGGER.info("Global actor loop entered thread: {}, tickIntervalMillis={}",
            Thread.currentThread().getName(), tickIntervalMillis);
        long nextTickAt = tickAction == null ? Long.MAX_VALUE
            : System.currentTimeMillis() + tickIntervalMillis;
        try {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try {
                    ProcessGlobalCommand first = inbox.poll(pollWaitMillis(nextTickAt), TimeUnit.MILLISECONDS);
                    if (first != null) {
                        execute(first);
                        drainOneFrame();
                    }
                    long now = System.currentTimeMillis();
                    if (tickAction != null && now >= nextTickAt) {
                        runTick(now);
                        nextTickAt = now + tickIntervalMillis;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    LOGGER.error("Error in global actor loop: {}", threadName, e);
                }
            }
        } finally {
            drainRemaining();
            LOGGER.info("Global actor loop stopped, thread: {}", Thread.currentThread().getName());
        }
    }

    /** 无 tick 时固定轮询超时；有 tick 时按到下一次 tick 的剩余时间等待，命令到达会立即唤醒。 */
    private long pollWaitMillis(long nextTickAt) {
        if (tickAction == null) {
            return ProcessActorConsts.POLL_TIMEOUT_MILLIS;
        }
        return Math.max(0L, nextTickAt - System.currentTimeMillis());
    }

    private void runTick(long nowMillis) {
        try {
            tickAction.accept(nowMillis);
        } catch (Exception e) {
            LOGGER.error("Error in global actor tick: {}", threadName, e);
        }
    }

    private void drainOneFrame() {
        int drained = 0;
        ProcessGlobalCommand command;
        while (drained < ProcessActorConsts.MAX_COMMANDS_PER_FRAME && (command = inbox.poll()) != null) {
            execute(command);
            drained++;
        }
    }

    private void drainRemaining() {
        ProcessGlobalCommand command;
        while ((command = inbox.poll()) != null) {
            execute(command);
        }
    }

    private void execute(ProcessGlobalCommand command) {
        try {
            command.execute();
        } catch (Exception e) {
            LOGGER.error("Error executing global command: {}", threadName, e);
        }
    }

    /** 停止全局 actor 并等待线程退出。 */
    public void shutdown() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        if (executor != null) {
            executor.shutdownNow();
            try {
                if (!executor.awaitTermination(ProcessActorConsts.SHUTDOWN_AWAIT_MILLIS, TimeUnit.MILLISECONDS)) {
                    LOGGER.warn("Global actor did not terminate within {} ms: {}",
                        ProcessActorConsts.SHUTDOWN_AWAIT_MILLIS, threadName);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                LOGGER.warn("Interrupted while waiting for global actor to stop: {}", threadName);
            }
        }
    }

    /**
     * 查询运行状态。
     *
     * @return 全局 actor 是否在运行
     */
    public boolean isRunning() {
        return running.get();
    }

    /**
     * 查询积压命令数。
     *
     * @return 当前待执行命令数
     */
    public int getQueueSize() {
        return inbox.size();
    }

    /**
     * 查询配置的 tick 间隔。
     *
     * @return tick 间隔（毫秒），0 表示无 tick
     */
    public long getTickIntervalMillis() {
        return tickIntervalMillis;
    }
}
