package com.gzc.just.play.last.war.centralserver.global;

import java.util.Objects;
import java.util.concurrent.Executor;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 把异步任务桥接到中心服全局 actor 命令队列的执行器适配器。
 *
 * <p>批次 8.2c-6c：{@code GuildManager} / {@code InventoryManager} / {@code QuestManager}
 * 的 8 处 {@code CompletableFuture.supplyAsync(..., executor)} 改用本执行器后，任务由
 * 全局 actor 单线程串行执行，不再各自持有独立线程池；{@code CompletableFuture} 返回契约
 * 与调用方 {@code .thenAccept} 保持不变。实现 {@link ProcessService} 进程级服务层契约；
 * 只依赖 {@link DispatchCommandSink} 的方向感知窄能力，SHALL NOT 反向依赖上层契约实现类。
 */
public class CentralActorExecutor implements Executor, ProcessService {

    private final DispatchCommandSink commandSink;

    /**
     * 构造桥接执行器。
     *
     * @param commandSink 把任务送入全局 actor 命令队列的方向感知窄接口
     */
    @Inject
    public CentralActorExecutor(DispatchCommandSink commandSink) {
        this.commandSink = Objects.requireNonNull(commandSink, "commandSink");
    }

    /**
     * 把任务投递到全局 actor 命令队列（唯一入口，方向由投递点显式声明）。
     *
     * @param command 待执行任务
     */
    @Override
    public void execute(Runnable command) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：异步任务由入站线程投递到全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            Objects.requireNonNull(command, "command"));
    }
}
