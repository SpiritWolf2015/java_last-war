package com.gzc.just.play.last.war.centralserver.bootstrap;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.CentralConnectionManagerConfig;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.di.CentralProcessSingletonSeed;
import com.gzc.just.play.last.war.centralserver.di.CentralRootComponent;
import com.gzc.just.play.last.war.centralserver.di.DaggerCentralRootComponent;
import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/**
 * 中心服启动壳的图入口：在 Spring 容器装配完成后一次性构建编译期 DI 图并启动全局 actor。
 *
 * <p>沿用批次 7 的 seed 过渡态：由启动壳把配置值、外部连接基础设施对象与现有进程级
 * 业务单例一次性传入图，业务类注解清除留 8.2d。TCP bind 与 Nacos 注册仍由
 * {@code VirtualThreadNettyServer} 既有流程承担，本类不重复拉起；
 * SHALL NOT 向图传入 {@code ApplicationContext}，SHALL NOT 容器反查。
 *
 * <p><b>批次 8.2c-6 三项偏差裁定下本子批的边界</b>：本轮只建骨架，
 * 6 个调度器（`MatchmakingService` 2 个定时、`BattleManager` 清理定时、
 * `GuildManager` / `InventoryManager` / `QuestManager` 短异步、
 * `AsyncPersistenceManager` 10 条消费循环）代码零改动。全局 actor 的
 * {@code CentralGlobalActorRuntime.TICK_INTERVAL_MILLIS} 是主循环驱动时钟，
 * 按裁定① SHALL NOT 据此把 {@code matchMgr.update()} 从 1000ms 改成 C++ 的 100ms，
 * 各业务定时任务的触发间隔由 8.2c-6b 按现有语义单独判断；
 * 按裁定② `AsyncPersistenceManager` 的长期消费循环 + JDBC 阻塞 I/O
 * 保留为独立 I/O 消费者、不进 8.2c-6b/6c 收敛范围；
 * 按裁定③ `BattleManager` 死字段本轮不删、另开 change 清理。
 * 本类 SHALL NOT 持有 {@code ExecutorService} / {@code ScheduledExecutorService}。
 */
@Component
public class CentralProcessGraphEntry {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralProcessGraphEntry.class);

    private final CentralServerConfig config;

    private final ServerConnectionManager serverConnectionManager;

    private final MatchmakingService matchmakingService;

    private final BattleManager battleManager;

    private CentralGlobalActorRuntime globalActor;

    /**
     * 构造图入口。
     *
     * @param config 中心服配置值对象
     * @param serverConnectionManager 中心服角色专属的服务器间连接管理器
     * @param matchmakingService 匹配业务状态中心
     * @param battleManager 战斗业务状态中心
     */
    public CentralProcessGraphEntry(CentralServerConfig config,
        @Qualifier(CentralConnectionManagerConfig.BEAN_NAME) ServerConnectionManager serverConnectionManager,
        MatchmakingService matchmakingService, BattleManager battleManager) {
        this.config = config;
        this.serverConnectionManager = serverConnectionManager;
        this.matchmakingService = matchmakingService;
        this.battleManager = battleManager;
    }

    /** 构建根组件并启动带 50ms 驱动时钟的全局 actor。 */
    @PostConstruct
    public void initializeGraph() {
        CentralProcessSingletonSeed seed = new CentralProcessSingletonSeed(config, serverConnectionManager,
            matchmakingService, battleManager);
        CentralRootComponent component = DaggerCentralRootComponent.builder()
            .singletonSeed(seed)
            .build();
        globalActor = component.globalActor();
        globalActor.start();
        LOGGER.info("Central process graph initialized: tickIntervalMillis={}, globalActor={}",
            CentralGlobalActorRuntime.TICK_INTERVAL_MILLIS, globalActor.getClass().getSimpleName());
    }

    /** 停止全局 actor。 */
    @PreDestroy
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
}
