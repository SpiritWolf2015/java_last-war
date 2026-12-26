package com.gzc.just.play.last.war.centralserver.global;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.actor.ThreadRouteValidator;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 把异步任务桥接到中心服全局 actor 命令队列的执行器适配器。
 *
 * <p>批次 8.2c-6c：{@code GuildManager} / {@code InventoryManager} / {@code QuestManager}
 * 的 8 处 {@code CompletableFuture.supplyAsync(..., executor)} 改用本执行器后，任务由
 * 全局 actor 单线程串行执行，不再各自持有独立线程池；{@code CompletableFuture} 返回契约
 * 与调用方 {@code .thenAccept} 保持不变。实现 {@link ProcessService} 进程级服务层契约；
 * 只依赖「把 Runnable 送走」的窄能力，SHALL NOT 反向依赖上层契约实现类。
 */
public class CentralActorExecutor implements Executor, ProcessService {

    private final Consumer<Runnable> commandSink;

    private final ThreadRouteValidator routeValidator = new ThreadRouteValidator();

    /**
     * 构造桥接执行器。
     *
     * @param commandSink 把任务送入全局 actor 命令队列的回调（由图入口传入 submit 适配）
     */
    public CentralActorExecutor(Consumer<Runnable> commandSink) {
        this.commandSink = Objects.requireNonNull(commandSink, "commandSink");
    }

    /**
     * 把任务投递到全局 actor 命令队列。
     *
     * @param command 待执行任务
     */
    @Override
    public void execute(Runnable command) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：异步任务由入站线程投递到全局 actor
        execute(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, command);
    }

    /**
     * 声明通信方向后把任务投递到全局 actor 命令队列。
     *
     * @param route 跨线程投递方向
     * @param command 待执行任务
     */
    public void execute(ThreadDispatchRoute route, Runnable command) {
        if (!routeValidator.isDeclared(route)) {
            throw new IllegalStateException("Dispatch route is not declared");
        }
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：异步任务由入站线程投递到全局 actor
        commandSink.accept(Objects.requireNonNull(command, "command"));
    }
}
