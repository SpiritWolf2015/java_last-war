package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * battle actor 运行时：承接 inbox、虚拟线程循环、message/command drain 与 stop/join 边界。
 */
public class BattleActorRuntime {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleActorRuntime.class);

    static final long TICK_INTERVAL_MS = 50L;

    static final int MAX_MESSAGES_PER_TICK = 256;

    static final int MAX_COMMANDS_PER_TICK = 1024;

    private final BattleSession session;

    private final BattleInbox inbox = new BattleInbox();

    private final AtomicBoolean running = new AtomicBoolean(false);

    private final AtomicBoolean started = new AtomicBoolean(false);

    private volatile Thread processingThread;

    public BattleActorRuntime(BattleSession session) {
        this.session = Objects.requireNonNull(session, "session");
    }

    public boolean start(Consumer<BattleInbox.NetMessage> messageConsumer, LongConsumer tickConsumer) {
        Objects.requireNonNull(messageConsumer, "messageConsumer");
        Objects.requireNonNull(tickConsumer, "tickConsumer");

        if (!started.compareAndSet(false, true)) {
            LOGGER.warn("Battle actor runtime already started: {} ({})", session.getBattleId(),
                session.getBattleName());
            return false;
        }

        running.set(true);
        // 对齐线程归属规范：先持有线程句柄并完成字段赋值，再启动线程，
        // 使写点回到 owner 线程启动之前（Thread.start() 自带发布边），消除「已启动但字段仍为 null」的窗口。
        Thread thread = Thread.ofVirtual()
            .name("BattleSession-" + session.getBattleId())
            .unstarted(() -> processBattleLogicLoop(messageConsumer, tickConsumer));
        processingThread = thread;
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
        running.set(false);
    }

    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        if (!running.get()) {
            LOGGER.warn("Battle {} is not running, ignoring message: {} from player {}",
                session.getBattleId(), messageId, playerId);
            return false;
        }
        return offerMessage(new BattleInbox.NetMessage(playerId, messageId, messageBytes, ctx));
    }

    public boolean submitCommand(BattleCommand cmd) {
        if (!running.get()) {
            LOGGER.warn("Battle {} is not running, ignoring command", session.getBattleId());
            return false;
        }
        return offerCommand(cmd);
    }

    boolean offerMessage(BattleInbox.NetMessage message) {
        return inbox.offerMessage(message);
    }

    boolean offerCommand(BattleCommand command) {
        return inbox.offerCommand(command);
    }

    boolean isInBattleThread() {
        Thread t = processingThread;
        return t != null && t == Thread.currentThread();
    }

    public boolean shouldEnqueueToBattleThread() {
        Thread t = processingThread;
        return running.get() && t != null && t != Thread.currentThread();
    }

    void drainOneFrame(Consumer<BattleInbox.NetMessage> messageConsumer, LongConsumer tickConsumer) {
        Objects.requireNonNull(messageConsumer, "messageConsumer");
        Objects.requireNonNull(tickConsumer, "tickConsumer");

        int drainedCmd = 0;
        while (drainedCmd < MAX_COMMANDS_PER_TICK) {
            BattleCommand cmd = inbox.pollCommand();
            if (cmd == null) {
                break;
            }
            executeCommand(cmd, "Error executing battle command: battleId={}");
            drainedCmd++;
        }

        int drainedMsg = 0;
        while (drainedMsg < MAX_MESSAGES_PER_TICK) {
            BattleInbox.NetMessage message = inbox.pollMessage();
            if (message == null) {
                break;
            }
            dispatchMessage(messageConsumer, message, "Error processing message {} from player {} in battle {}");
            drainedMsg++;
        }

        tickConsumer.accept(System.currentTimeMillis());
    }

    public int getMessageQueueSize() {
        return inbox.getMessageQueueSize();
    }

    public int getCommandQueueSize() {
        return inbox.getCommandQueueSize();
    }

    public int getQueueSize() {
        return getMessageQueueSize() + getCommandQueueSize();
    }

    public boolean isRunning() {
        return running.get();
    }

    public Thread getProcessingThread() {
        return processingThread;
    }

    private void processBattleLogicLoop(Consumer<BattleInbox.NetMessage> messageConsumer, LongConsumer tickConsumer) {
        LOGGER.info("Started battle logic processing loop for battle: {} ({}) in thread: {}",
            session.getBattleId(), session.getBattleName(), Thread.currentThread().getName());

        long nextTickAt = System.currentTimeMillis();

        try {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try {
                    drainOneFrame(messageConsumer, tickConsumer);

                    nextTickAt += TICK_INTERVAL_MS;
                    long sleepMs = nextTickAt - System.currentTimeMillis();
                    if (sleepMs > 0) {
                        Thread.sleep(sleepMs);
                    } else {
                        nextTickAt = System.currentTimeMillis();
                    }
                } catch (InterruptedException e) {
                    LOGGER.info("Battle {} processing thread interrupted", session.getBattleId());
                    break;
                } catch (Exception e) {
                    LOGGER.error("Error in battle {} processing loop", session.getBattleId(), e);
                }
            }
        } finally {
            drainRemainingInputs(messageConsumer);
            LOGGER.info("Stopped battle logic processing loop for battle: {} ({})",
                session.getBattleId(), session.getBattleName());
        }
    }

    private void drainRemainingInputs(Consumer<BattleInbox.NetMessage> messageConsumer) {
        while (!inbox.isEmpty()) {
            BattleCommand cmd = inbox.pollCommand();
            if (cmd != null) {
                executeCommand(cmd, "Error executing remaining battle command: {}");
                continue;
            }

            BattleInbox.NetMessage message = inbox.pollMessage();
            if (message != null) {
                dispatchMessage(messageConsumer, message,
                    "Error processing remaining message {} from player {} in battle {}");
            }

        }
    }

    private void executeCommand(BattleCommand command, String errorPattern) {
        try {
            command.execute(session);
        } catch (Exception e) {
            LOGGER.error(errorPattern, session.getBattleId(), e);
        }
    }

    private void dispatchMessage(Consumer<BattleInbox.NetMessage> messageConsumer,
        BattleInbox.NetMessage message,
        String errorPattern) {
        try {
            messageConsumer.accept(message);
        } catch (Exception e) {
            LOGGER.error(errorPattern, message.getMessageId(), message.getPlayerId(), session.getBattleId(), e);
        }
    }

    private void joinProcessingThread() {
        Thread t = processingThread;
        if (t != null && t.isAlive() && t != Thread.currentThread()) {
            try {
                t.join(2000);
            } catch (InterruptedException e) {
                LOGGER.warn("Interrupted while waiting for battle thread to stop: {}", session.getBattleId(), e);
                Thread.currentThread().interrupt();
            }
        }
    }
}
