package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * battle actor 运行时：承接虚拟线程循环、message/command drain 与 stop/join 边界。
 *
 * <p>inbox、owner 线程句柄与运行状态全部下沉到 {@link BattleThreadContext}，
 * 本类 SHALL NOT 持有战斗根对象引用；命令由上下文绑定的执行器执行。
 */
@BattleScope
public class BattleActorRuntime implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleActorRuntime.class);

    private final BattleThreadContext context;

    private final BattleTickDispatcher tickDispatcher;

    private final AtomicBoolean started = new AtomicBoolean(false);

    @Inject
    public BattleActorRuntime(BattleThreadContext context, BattleTickDispatcher tickDispatcher) {
        this.context = Objects.requireNonNull(context, "context");
        this.tickDispatcher = Objects.requireNonNull(tickDispatcher, "tickDispatcher");
    }

    public boolean start(Consumer<NetMessage> messageConsumer) {
        Objects.requireNonNull(messageConsumer, "messageConsumer");

        if (!started.compareAndSet(false, true)) {
            LOGGER.warn("Battle actor runtime already started: {} ({})", context.getBattleId(),
                context.getBattleName());
            return false;
        }

        context.markRunning();
        // 对齐线程归属规范：先持有线程句柄并完成字段赋值，再启动线程，
        // 使写点回到 owner 线程启动之前（Thread.start() 自带发布边），消除「已启动但字段仍为 null」的窗口。
        Thread thread = Thread.ofVirtual()
            .name("BattleSession-" + context.getBattleId())
            .unstarted(new BattleLogicLoopTask(this, messageConsumer, tickDispatcher));
        context.bindProcessingThread(thread);
        thread.start();
        return true;
    }

    public void stop(BattleCommand stopCommand) {
        Objects.requireNonNull(stopCommand, "stopCommand");

        if (shouldEnqueueToBattleThread()) {
            // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：battle 外线程 → 每战斗 actor 线程
            context.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, stopCommand);
            joinProcessingThread();
            return;
        }

        executeCommand(stopCommand, "Error executing battle stop command: battleId={}");
        joinProcessingThread();
    }

    public void markStoppedInBattleThread() {
        context.markStoppedInBattleThread();
    }

    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        if (!context.isRunning()) {
            LOGGER.warn("Battle {} is not running, ignoring message: {} from player {}",
                context.getBattleId(), messageId, playerId);
            return false;
        }
        return offerMessage(new NetMessage(playerId, messageId, messageBytes, ctx));
    }

    boolean offerMessage(NetMessage message) {
        return context.offerMessage(message);
    }

    /** 声明通信方向后转发到上下文（框架命令通道自身）。 */
    // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：battle 外线程 → 每战斗 actor 线程
    public boolean offerCommand(BattleCommand command) {
        return context.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, command);
    }

    public boolean isInBattleThread() {
        return context.isInBattleThread();
    }

    public boolean shouldEnqueueToBattleThread() {
        return context.shouldEnqueueToBattleThread();
    }

    void drainOneFrame(Consumer<NetMessage> messageConsumer, LongConsumer tickConsumer) {
        Objects.requireNonNull(messageConsumer, "messageConsumer");
        Objects.requireNonNull(tickConsumer, "tickConsumer");

        int drainedCmd = 0;
        while (drainedCmd < BattleActorRuntimeConsts.MAX_COMMANDS_PER_TICK) {
            BattleCommand cmd = context.pollCommand();
            if (cmd == null) {
                break;
            }
            executeCommand(cmd, "Error executing battle command: battleId={}");
            drainedCmd++;
        }

        int drainedMsg = 0;
        while (drainedMsg < BattleActorRuntimeConsts.MAX_MESSAGES_PER_TICK) {
            NetMessage message = context.pollMessage();
            if (message == null) {
                break;
            }
            dispatchMessage(messageConsumer, message, "Error processing message {} from player {} in battle {}");
            drainedMsg++;
        }

        tickConsumer.accept(System.currentTimeMillis());
    }

    public int getMessageQueueSize() {
        return context.getMessageQueueSize();
    }

    public int getCommandQueueSize() {
        return context.getCommandQueueSize();
    }

    public int getQueueSize() {
        return getMessageQueueSize() + getCommandQueueSize();
    }

    public boolean isRunning() {
        return context.isRunning();
    }

    public Thread getProcessingThread() {
        return context.getProcessingThread();
    }

    void processBattleLogicLoop(Consumer<NetMessage> messageConsumer, LongConsumer tickConsumer) {
        LOGGER.info("Started battle logic processing loop for battle: {} ({}) in thread: {}",
            context.getBattleId(), context.getBattleName(), Thread.currentThread().getName());

        long nextTickAt = System.currentTimeMillis();
        long nextHeartbeatAt = System.currentTimeMillis() + BattleActorRuntimeConsts.HEARTBEAT_INTERVAL_MS;

        try {
            while (context.isRunning() && !Thread.currentThread().isInterrupted()) {
                try {
                    drainOneFrame(messageConsumer, tickConsumer);

                    long nowMillis = System.currentTimeMillis();
                    if (nowMillis >= nextHeartbeatAt) {
                        nextHeartbeatAt = nowMillis + BattleActorRuntimeConsts.HEARTBEAT_INTERVAL_MS;
                        tickDispatcher.dispatchHeartbeatTick(nowMillis);
                    }

                    nextTickAt += BattleActorRuntimeConsts.TICK_INTERVAL_MS;
                    long sleepMs = nextTickAt - System.currentTimeMillis();
                    if (sleepMs > 0) {
                        Thread.sleep(sleepMs);
                    } else {
                        nextTickAt = System.currentTimeMillis();
                    }
                } catch (InterruptedException e) {
                    LOGGER.info("Battle {} processing thread interrupted", context.getBattleId());
                    break;
                } catch (Exception e) {
                    LOGGER.error("Error in battle {} processing loop", context.getBattleId(), e);
                }
            }
        } finally {
            drainRemainingInputs(messageConsumer);
            LOGGER.info("Stopped battle logic processing loop for battle: {} ({})",
                context.getBattleId(), context.getBattleName());
        }
    }

    private void drainRemainingInputs(Consumer<NetMessage> messageConsumer) {
        while (!context.isInboxEmpty()) {
            BattleCommand cmd = context.pollCommand();
            if (cmd != null) {
                executeCommand(cmd, "Error executing remaining battle command: {}");
                continue;
            }

            NetMessage message = context.pollMessage();
            if (message != null) {
                dispatchMessage(messageConsumer, message,
                    "Error processing remaining message {} from player {} in battle {}");
            }

        }
    }

    private void executeCommand(BattleCommand command, String errorPattern) {
        try {
            context.executeCommand(command);
        } catch (Exception e) {
            LOGGER.error(errorPattern, context.getBattleId(), e);
        }
    }

    private void dispatchMessage(Consumer<NetMessage> messageConsumer,
        NetMessage message,
        String errorPattern) {
        try {
            messageConsumer.accept(message);
        } catch (Exception e) {
            LOGGER.error(errorPattern, message.getMessageId(), message.getPlayerId(), context.getBattleId(), e);
        }
    }

    private void joinProcessingThread() {
        Thread t = context.getProcessingThread();
        if (t != null && t.isAlive() && t != Thread.currentThread()) {
            try {
                t.join(2000);
            } catch (InterruptedException e) {
                LOGGER.warn("Interrupted while waiting for battle thread to stop: {}", context.getBattleId(), e);
                Thread.currentThread().interrupt();
            }
        }
    }
}
