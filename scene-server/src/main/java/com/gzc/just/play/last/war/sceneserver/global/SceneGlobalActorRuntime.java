package com.gzc.just.play.last.war.sceneserver.global;

import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

/**
 * 进程全局 actor 运行时：单条虚拟线程串行执行跨战斗命令。
 *
 * <p>全局线程独占进程级注册表与消息路由；外部线程只经 {@link #submit(SceneGlobalCommand)}
 * 投递命令，SHALL NOT 持有战斗状态引用。线程经 {@link VirtualExecutors} 创建并带业务语义名，
 * 任务体异常 SHALL 被捕获记业务日志而非静默丢失，持有方 SHALL 提供 shutdown 关闭路径。
 */
@Component
public class SceneGlobalActorRuntime implements ProcessController {

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneGlobalActorRuntime.class);

    private static final String THREAD_NAME = "scene-global-actor";

    private static final long POLL_TIMEOUT_MILLIS = 50L;

    private static final long SHUTDOWN_AWAIT_MILLIS = 2000L;

    private static final int MAX_COMMANDS_PER_FRAME = 1024;

    private final SceneGlobalInbox inbox;

    private final AtomicBoolean running = new AtomicBoolean(false);

    private final AtomicBoolean started = new AtomicBoolean(false);

    private ExecutorService executor;

    /** 以默认容量输入箱构造运行时。 */
    public SceneGlobalActorRuntime() {
        this(new SceneGlobalInbox());
    }

    /**
     * 以指定输入箱构造运行时。
     *
     * @param inbox 全局命令输入箱
     */
    public SceneGlobalActorRuntime(SceneGlobalInbox inbox) {
        this.inbox = Objects.requireNonNull(inbox, "inbox");
    }

    /**
     * 启动全局 actor 线程。
     *
     * @return 首次启动返回 true；重复启动返回 false
     */
    public boolean start() {
        if (!started.compareAndSet(false, true)) {
            LOGGER.warn("Scene global actor runtime already started");
            return false;
        }
        executor = VirtualExecutors.newVirtualPerTaskExecutor(THREAD_NAME);
        running.set(true);
        executor.submit(this::runLoop);
        LOGGER.info("Started scene global actor loop, thread name prefix: vt-{}-", THREAD_NAME);
        return true;
    }

    /**
     * 投递一条全局命令。
     *
     * @param command 待执行命令
     * @return 成功入队返回 true；未运行、命令为空或队列已满返回 false
     */
    public boolean submit(SceneGlobalCommand command) {
        if (command == null) {
            return false;
        }
        if (!running.get()) {
            LOGGER.warn("Scene global actor is not running, ignoring command");
            return false;
        }
        boolean accepted = inbox.offer(command);
        if (!accepted) {
            LOGGER.error("Scene global actor command queue is full, command rejected");
        }
        return accepted;
    }

    private void runLoop() {
        LOGGER.info("Scene global actor loop entered thread: {}", Thread.currentThread().getName());
        try {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try {
                    SceneGlobalCommand first = inbox.poll(POLL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
                    if (first != null) {
                        execute(first);
                        drainOneFrame();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    LOGGER.error("Error in scene global actor loop", e);
                }
            }
        } finally {
            drainRemaining();
            LOGGER.info("Scene global actor loop stopped, thread: {}", Thread.currentThread().getName());
        }
    }

    private void drainOneFrame() {
        int drained = 0;
        SceneGlobalCommand command;
        while (drained < MAX_COMMANDS_PER_FRAME && (command = inbox.poll()) != null) {
            execute(command);
            drained++;
        }
    }

    private void drainRemaining() {
        SceneGlobalCommand command;
        while ((command = inbox.poll()) != null) {
            execute(command);
        }
    }

    private void execute(SceneGlobalCommand command) {
        try {
            command.execute();
        } catch (Exception e) {
            LOGGER.error("Error executing scene global command", e);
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
                if (!executor.awaitTermination(SHUTDOWN_AWAIT_MILLIS, TimeUnit.MILLISECONDS)) {
                    LOGGER.warn("Scene global actor did not terminate within {} ms", SHUTDOWN_AWAIT_MILLIS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                LOGGER.warn("Interrupted while waiting for scene global actor to stop");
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
}
