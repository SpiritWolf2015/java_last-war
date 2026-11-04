package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 战斗级线程上下文：承接 inbox、owner 虚拟线程句柄与运行状态。
 *
 * <p>把「线程归属判定 + 命令/消息投递 + 命令执行」收口到一处，使
 * BattleThreadGateHelper、{@link BattleActorRuntime} 与 {@link BattleSession}
 * 共享同一份状态，不再各自复制判定逻辑。本对象 SHALL NOT 持有战斗根对象引用：
 * 命令执行所需的 session 由工厂在装配期以 {@link CommandExecutor} 形式绑定。
 */
public class BattleThreadContext {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleThreadContext.class);

    /** 命令执行器：把 {@link BattleCommand} 绑定到本场战斗根对象后执行。 */
    @FunctionalInterface
    public interface CommandExecutor {

        /**
         * 执行一条战斗命令。
         *
         * @param command 待执行命令
         * @throws Exception 命令执行异常，由调用方统一记录
         */
        void execute(BattleCommand command) throws Exception;
    }

    private final long battleId;

    private final String battleName;

    private final BattleInbox inbox = new BattleInbox();

    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile Thread processingThread;

    private volatile CommandExecutor commandExecutor;

    public BattleThreadContext(long battleId, String battleName) {
        this.battleId = battleId;
        this.battleName = battleName;
    }

    public long getBattleId() {
        return battleId;
    }

    public String getBattleName() {
        return battleName;
    }

    public void bindCommandExecutor(CommandExecutor commandExecutor) {
        this.commandExecutor = commandExecutor;
    }

    /**
     * 执行一条战斗命令。
     *
     * @param command 待执行命令
     * @throws Exception 执行器未绑定或命令抛出的异常
     */
    public void executeCommand(BattleCommand command) throws Exception {
        CommandExecutor executor = commandExecutor;
        if (executor == null) {
            throw new IllegalStateException("Battle command executor is not bound");
        }
        executor.execute(command);
    }

    /**
     * 统一写入入口：battle 线程内直接执行，battle 外线程投递到 inbox。
     *
     * @param command 待执行命令
     * @return 已被内联执行或成功入队时返回 true
     */
    public boolean submitCommand(BattleCommand command) {
        if (command == null) {
            return false;
        }
        if (isRunning() && isInBattleThread()) {
            try {
                executeCommand(command);
                return true;
            } catch (Exception e) {
                LOGGER.error("Error executing inline battle command: battleId={}", battleId, e);
                return false;
            }
        }
        if (!isRunning()) {
            LOGGER.warn("Battle {} is not running, ignoring command", battleId);
            return false;
        }
        return offerCommand(command);
    }

    public boolean isInBattleThread() {
        Thread t = processingThread;
        return t != null && t == Thread.currentThread();
    }

    public boolean shouldEnqueueToBattleThread() {
        Thread t = processingThread;
        return running.get() && t != null && t != Thread.currentThread();
    }

    public boolean isRunning() {
        return running.get();
    }

    public void markRunning() {
        running.set(true);
    }

    public void markStoppedInBattleThread() {
        running.set(false);
    }

    public void bindProcessingThread(Thread thread) {
        this.processingThread = thread;
    }

    public Thread getProcessingThread() {
        return processingThread;
    }

    public boolean offerMessage(BattleInbox.NetMessage message) {
        return inbox.offerMessage(message);
    }

    public boolean offerCommand(BattleCommand command) {
        return inbox.offerCommand(command);
    }

    public BattleInbox.NetMessage pollMessage() {
        return inbox.pollMessage();
    }

    public BattleCommand pollCommand() {
        return inbox.pollCommand();
    }

    public boolean isInboxEmpty() {
        return inbox.isEmpty();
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
}
