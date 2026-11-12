package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * battle actor 运行时：承接虚拟线程循环、message/command drain 与 stop/join 边界。
 *
 * <p>inbox、owner 线程句柄与运行状态全部下沉到 {@link BattleThreadContext}，
 * 本类 SHALL NOT 持有战斗根对象引用；命令由上下文绑定的执行器执行。
 */
public class BattleActorRuntime {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleActorRuntime.class);

    static final long TICK_INTERVAL_MS = 50L;

    /** 心跳阶段推进节拍（对齐 C++ 每 actor 100ms 的 OnBattleHeartBeat 定时器）。 */
    static final long HEARTBEAT_INTERVAL_MS = 100L;

    static final int MAX_MESSAGES_PER_TICK = 256;

    static final int MAX_COMMANDS_PER_TICK = 1024;

    private final BattleThreadContext context;

    private final BattleTickDispatcher tickDispatcher;

    private final AtomicBoolean started = new AtomicBoolean(false);

    public BattleActorRuntime(BattleThreadContext context, BattleTickDispatcher tickDispatcher) {
        this.context = Objects.requireNonNull(context, "context");
        this.tickDispatcher = Objects.requireNonNull(tickDispatcher, "tickDispatcher");
    }

    public boolean start(Consumer<BattleInbox.NetMessage> messageConsumer) {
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
            .unstarted(() -> processBattleLogicLoop(messageConsumer, tickDispatcher));
        context.bindProcessingThread(thread);
        thread.start();
        return true;
    }

    public void stop(BattleCommand stopCommand) {
        Objects.requireNonNull(stopCommand, "stopCommand");

        if (shouldEnqueueToBattleThread()) {
            submitCommand(stopCommand);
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
        return offerMessage(new BattleInbox.NetMessage(playerId, messageId, messageBytes, ctx));
    }

    public boolean submitCommand(BattleCommand cmd) {
        return context.submitCommand(cmd);
    }

    boolean offerMessage(BattleInbox.NetMessage message) {
        return context.offerMessage(message);
    }

    boolean offerCommand(BattleCommand command) {
        return context.offerCommand(command);
    }

    boolean isInBattleThread() {
        return context.isInBattleThread();
    }

    public boolean shouldEnqueueToBattleThread() {
        return context.shouldEnqueueToBattleThread();
    }

    void drainOneFrame(Consumer<BattleInbox.NetMessage> messageConsumer, LongConsumer tickConsumer) {
        Objects.requireNonNull(messageConsumer, "messageConsumer");
        Objects.requireNonNull(tickConsumer, "tickConsumer");

        int drainedCmd = 0;
        while (drainedCmd < MAX_COMMANDS_PER_TICK) {
            BattleCommand cmd = context.pollCommand();
            if (cmd == null) {
                break;
            }
            executeCommand(cmd, "Error executing battle command: battleId={}");
            drainedCmd++;
        }

        int drainedMsg = 0;
        while (drainedMsg < MAX_MESSAGES_PER_TICK) {
            BattleInbox.NetMessage message = context.pollMessage();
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

    private void processBattleLogicLoop(Consumer<BattleInbox.NetMessage> messageConsumer, LongConsumer tickConsumer) {
        LOGGER.info("Started battle logic processing loop for battle: {} ({}) in thread: {}",
            context.getBattleId(), context.getBattleName(), Thread.currentThread().getName());

        long nextTickAt = System.currentTimeMillis();
        long nextHeartbeatAt = System.currentTimeMillis() + HEARTBEAT_INTERVAL_MS;

        try {
            while (context.isRunning() && !Thread.currentThread().isInterrupted()) {
                try {
                    drainOneFrame(messageConsumer, tickConsumer);

                    long nowMillis = System.currentTimeMillis();
                    if (nowMillis >= nextHeartbeatAt) {
                        nextHeartbeatAt = nowMillis + HEARTBEAT_INTERVAL_MS;
                        tickDispatcher.dispatchHeartbeatTick(nowMillis);
                    }

                    nextTickAt += TICK_INTERVAL_MS;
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

    private void drainRemainingInputs(Consumer<BattleInbox.NetMessage> messageConsumer) {
        while (!context.isInboxEmpty()) {
            BattleCommand cmd = context.pollCommand();
            if (cmd != null) {
                executeCommand(cmd, "Error executing remaining battle command: {}");
                continue;
            }

            BattleInbox.NetMessage message = context.pollMessage();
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

    private void dispatchMessage(Consumer<BattleInbox.NetMessage> messageConsumer,
        BattleInbox.NetMessage message,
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
