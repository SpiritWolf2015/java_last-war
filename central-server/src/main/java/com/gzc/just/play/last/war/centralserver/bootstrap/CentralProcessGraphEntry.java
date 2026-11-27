package com.gzc.just.play.last.war.centralserver.bootstrap;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.inject.Named;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.CentralConnectionManagerConfig;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.config.CentralServerDeserializerConfig;
import com.gzc.just.play.last.war.centralserver.di.CentralProcessSingletonSeed;
import com.gzc.just.play.last.war.centralserver.di.CentralRootComponent;
import com.gzc.just.play.last.war.centralserver.di.DaggerCentralRootComponent;
import com.gzc.just.play.last.war.centralserver.global.CentralActorExecutor;
import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.HandlerCollectionContribution;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;

/**
 * 中心服启动壳的图入口：由 {@code CentralRuntimeBootstrap} 显式调用，一次性构建编译期 DI 图并启动全局 actor。
 *
 * <p>沿用批次 7 的 seed 过渡态：由启动壳把配置值、外部连接基础设施对象与现有进程级
 * 业务单例一次性传入图，业务类注解清除留 8.2d。TCP bind 与 Nacos 注册仍由
 * {@code VirtualThreadNettyServer} 既有流程承担，本类不重复拉起；
 * SHALL NOT 向图传入容器上下文，SHALL NOT 容器反查。
 *
 * <p><b>批次 8.2c-6b 定时调度器收敛</b>：把 {@code MatchmakingService} 的
 * {@code processMatching} 与 {@code matchMgr.update()}、
 * {@code BattleManager} 的 {@code cleanupExpiredBattles}（60000ms）三个定时任务
 * 从独立 {@code ScheduledExecutorService} 收进全局 actor 的 tick 按时间判断触发。
 * 2026-11-27 按 C++ 考古结论把两个匹配任务间隔收敛为 {@code c_matcherDelay=100}
 * 的 100ms（见 change activate-battle-full-chain 的 spec delta S1/S2）。全局 actor 的
 * {@code CentralGlobalActorRuntime.TICK_INTERVAL_MILLIS} 只是主循环驱动时钟，
 * SHALL NOT 与业务定时任务间隔混淆。
 *
 * <p><b>批次 8.2c-6c 短异步收敛</b>：{@code GuildManager}(5) / {@code InventoryManager}(1) /
 * {@code QuestManager}(2) 共 8 处 {@code CompletableFuture.supplyAsync(..., executor)} 的
 * executor 改为 {@code CentralActorExecutor}，任务投递到全局 actor 命令队列串行执行；
 * 保留 {@code CompletableFuture} 返回契约与 {@code GuildHandler} 的 {@code .thenAccept}
 * 调用方零改动。桥接器由本类构造后注入三个 Manager，注入 SHALL 在
 * {@code globalActor.start()} 之前完成，且只依赖窄回调、不向 Manager 传入全局 actor 本体。
 *
 * <p>按裁定② {@code AsyncPersistenceManager} 的 10 条长期消费循环 + JDBC 阻塞 I/O
 * 保留为独立 I/O 消费者、不进 8.2c-6b/6c 收敛范围；按裁定③ {@code BattleManager}
 * 死字段本轮不删、另开 change 清理。
 * 本类 SHALL NOT 持有 {@code ExecutorService} / {@code ScheduledExecutorService}。
 */
public class CentralProcessGraphEntry implements HandlerCollectionContribution, DeserializerConfigContribution {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralProcessGraphEntry.class);

    private final List<SimpleMessageHandler> springHandlers;

    private Set<SimpleMessageHandler> handlers = Set.of();

    /** 匹配处理触发间隔（毫秒）：对齐 C++ c_matcherDelay = 100（2026-11-27 考古结论）。 */
    static final long MATCHING_INTERVAL_MILLIS = 100L;

    /** 匹配列表判定触发间隔（毫秒）：对齐 C++ c_matcherDelay = 100（2026-11-27 考古结论）。 */
    static final long MATCH_MGR_UPDATE_INTERVAL_MILLIS = 100L;

    /** 过期战斗清理触发间隔（毫秒）：对齐原 scheduleWithFixedDelay 的 60000ms，按裁定①保持。 */
    static final long BATTLE_CLEANUP_INTERVAL_MILLIS = 60_000L;

    private final CentralServerConfig config;

    private final ServerConnectionManager serverConnectionManager;

    private final MatchmakingService matchmakingService;

    private final BattleManager battleManager;

    private final GuildManager guildManager;

    private final InventoryManager inventoryManager;

    private final QuestManager questManager;

    private CentralGlobalActorRuntime globalActor;

    /** 全局 actor 命令通道：图初始化后由启动壳取出，显式注入给需要收口的消息处理器。 */
    private Consumer<Runnable> commandSink;

    /**
     * 构造图入口。
     *
     * @param config 中心服配置值对象
     * @param serverConnectionManager 中心服角色专属的服务器间连接管理器
     * @param matchmakingService 匹配业务状态中心
     * @param battleManager 战斗业务状态中心
     * @param guildManager 公会业务状态中心
     * @param inventoryManager 背包业务状态中心
     * @param questManager 任务业务状态中心
     */
    public CentralProcessGraphEntry(CentralServerConfig config,
        @Named(CentralConnectionManagerConfig.BEAN_NAME) ServerConnectionManager serverConnectionManager,
        MatchmakingService matchmakingService, BattleManager battleManager,
        GuildManager guildManager, InventoryManager inventoryManager, QuestManager questManager,
        List<SimpleMessageHandler> springHandlers) {
        this.config = config;
        this.serverConnectionManager = serverConnectionManager;
        this.matchmakingService = matchmakingService;
        this.battleManager = battleManager;
        this.guildManager = guildManager;
        this.inventoryManager = inventoryManager;
        this.questManager = questManager;
        this.springHandlers = springHandlers;
    }

    /** 构建根组件、注册 3 个定时任务、注入桥接执行器并启动全局 actor，由启动壳显式调用。 */
    public void initializeGraph() {
        CentralProcessSingletonSeed seed = new CentralProcessSingletonSeed(config, serverConnectionManager,
            matchmakingService, battleManager);
        CentralRootComponent component = DaggerCentralRootComponent.builder()
            .singletonSeed(seed)
            .springHandlers(springHandlers)
            .build();
        globalActor = component.globalActor();
        handlers = component.handlers();
        // 按 C++ 结论注册 100ms 匹配节拍，注册 SHALL 在 start() 之前完成
        globalActor.registerPeriodicTask(MATCHING_INTERVAL_MILLIS, new ProcessMatchingTask(matchmakingService));
        globalActor.registerPeriodicTask(MATCH_MGR_UPDATE_INTERVAL_MILLIS, new UpdateMatchMgrTask(matchmakingService));
        globalActor.registerPeriodicTask(BATTLE_CLEANUP_INTERVAL_MILLIS, new BattleCleanupTask(battleManager));
        // 8.2c-6c：8 处 supplyAsync 改走全局 actor 命令队列，注入 SHALL 在 start() 之前完成
        // 命令通道由图入口持有并暴露，供启动壳注入给三个 battle handler（依赖接线收口）
        ActorCommandSink actorCommandSink = new ActorCommandSink(globalActor);
        commandSink = actorCommandSink;
        CentralActorExecutor actorExecutor = new CentralActorExecutor(actorCommandSink);
        guildManager.setActorExecutor(actorExecutor);
        inventoryManager.setActorExecutor(actorExecutor);
        questManager.setActorExecutor(actorExecutor);
        globalActor.start();
        LOGGER.info("Central process graph initialized: tickIntervalMillis={}, periodicTasks={}, globalActor={}",
            CentralGlobalActorRuntime.TICK_INTERVAL_MILLIS, globalActor.getPeriodicTaskCount(),
            globalActor.getClass().getSimpleName());
    }

    /** 停止全局 actor，由启动壳关闭时显式调用。 */
    public void shutdownGraph() {
        if (globalActor != null) {
            globalActor.shutdown();
        }
    }

    /**
     * 查询当前由图持有的全局 actor。
     *
     * @return 全局 actor，图未初始化时返回 null
     */
    CentralGlobalActorRuntime getGlobalActor() {
        return globalActor;
    }

    /**
     * 查询全局 actor 命令通道，供启动壳显式注入给需要收口的消息处理器。
     *
     * @return 命令通道，图未初始化时返回 null
     */
    Consumer<Runnable> getActorCommandSink() {
        return commandSink;
    }

    @Override
    public Set<SimpleMessageHandler> handlers() {
        return handlers;
    }

    /** 贡献本服的反序列化配置源（8.2d-2-4c，替代 @Component 扫描）。 */
    @Override
    public Set<DeserializerConfigSource> configs() {
        return Set.of(new CentralServerDeserializerConfig());
    }
}
