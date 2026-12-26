package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.concurrent.atomic.AtomicBoolean;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * 战斗级线程上下文：承接 inbox、owner 虚拟线程句柄与运行状态。
 *
 * <p>把「线程归属判定 + 命令/消息投递 + 命令执行」收口到一处，使
 * BattleThreadGateHelper、{@link BattleActorRuntime} 与 {@link BattleSession}
 * 共享同一份状态，不再各自复制判定逻辑。本对象 SHALL NOT 持有战斗根对象引用：
 * 命令执行所需的 session 由工厂在装配期以 {@link CommandExecutor} 形式绑定。
 */
@BattleScope
public class BattleThreadContext implements InBattleDao {

    private final long battleId;

    private final String battleName;

    private final BattleInbox inbox = new BattleInbox();

    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile Thread processingThread;

    private volatile CommandExecutor commandExecutor;

    @Inject
    public BattleThreadContext(BattleSeed seed) {
        this(seed.getBattleId(), seed.getBattleName());
    }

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

    public boolean offerMessage(NetMessage message) {
        return inbox.offerMessage(message);
    }

    /**
     * 跨线程入队入口：battle 外线程投递命令到 inbox，由 owner 线程消费执行。
     *
     * <p>同线程调用 SHALL 直接调用业务方法，SHALL NOT 经命令通道绕行。
     *
     * @param command 待执行命令
     * @return 成功入队时返回 true
     */
    public boolean offerCommand(BattleCommand command) {
        return enqueue(ThreadDispatchRoute.PROCESS_TO_BATTLE, command);
    }

    /**
     * 声明通信方向后跨线程入队（旧重载保留至全部投递点迁移完成）。
     *
     * @param route 跨线程投递方向
     * @param command 待执行命令
     * @return 成功入队时返回 true
     */
    public boolean offerCommand(ThreadDispatchRoute route, BattleCommand command) {
        if (route == null || command == null) {
            return false;
        }
        return enqueue(route, command);
    }

    /** 统一入队实现，避免新旧重载各复制一份 inbox 调用。 */
    // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：battle 外线程 → 每战斗 actor 线程
    private boolean enqueue(ThreadDispatchRoute route, BattleCommand command) {
        if (route == null) {
            return false;
        }
        return inbox.offerCommand(command);
    }

    public NetMessage pollMessage() {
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
