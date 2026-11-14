package com.gzc.just.play.last.war.allinone.listener;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.allinone.orchestration.ServerDependencyGraph;
import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;
import com.gzc.just.play.last.war.allinone.orchestration.ServerType;

/**
 * All-in-One 启动完成监听器：按依赖图的拓扑顺序校验五个核心服务器就绪。
 *
 * <p>批次 8.2c-8a 编排顺序落地：{@link ServerDependencyGraph#getStartupOrder()} 由本类
 * 首次接入启动壳，SHALL NOT 再以 warn 静默降级跳过校验；任一服务器 bean 缺失、或依赖
 * 未按拓扑序先就绪时 SHALL 显式失败，避免带病启动。就绪判据为
 * {@link ServerStateManager#getServerBean(ServerType)} 非空（bean 已注册并初始化完成，
 * 与 ApplicationReadyEvent 语义一致）；{@code isServerReady()} 依赖尚未被驱动的状态机，
 * 初值恒为 UNINITIALIZED，SHALL NOT 作为本校验的判据。
 *
 * <p>本类不改动 {@code @ComponentScan} / {@code @Import} / Nacos 注册时序；
 * 收窄扫描、显式构造五个图入口与冒烟留 8.2c-8b（硬依赖 8.2d 完成后推进）。
 */
@Component
public class AllInOneStartupListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneStartupListener.class);

    private final ServerDependencyGraph dependencyGraph;

    private final ServerStateManager stateManager;

    /**
     * 构造启动完成监听器。
     *
     * @param dependencyGraph 服务器依赖图，提供拓扑启动顺序
     * @param stateManager 服务器状态管理器，提供五服 bean 名映射与实例查询
     */
    public AllInOneStartupListener(ServerDependencyGraph dependencyGraph, ServerStateManager stateManager) {
        this.dependencyGraph = dependencyGraph;
        this.stateManager = stateManager;
    }

    /**
     * 监听应用启动完成事件，并按键依赖顺序校验核心服务器。
     *
     * @param event 应用就绪事件
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady(ApplicationReadyEvent event) {
        LOGGER.info("============================================================");
        LOGGER.info("All-in-One Server Application is ready");
        LOGGER.info("  - HTTP Server on port 8088");
        LOGGER.info("============================================================");
        verifyServersInStartupOrder();
    }

    /**
     * 按拓扑顺序校验五个核心服务器就绪，任一项不满足即显式失败。
     *
     * <p>校验三项：启动顺序覆盖全部 {@link ServerType}；每个服务器的依赖已在序中先就绪；
     * 每个服务器 bean 已注册。失败抛 {@link IllegalStateException}，SHALL NOT 静默降级。
     *
     * @throws IllegalStateException 启动顺序不完整、依赖未先就绪或服务器 bean 缺失
     */
    void verifyServersInStartupOrder() {
        List<ServerType> startupOrder = dependencyGraph.getStartupOrder();
        if (startupOrder.size() != ServerType.values().length) {
            throw new IllegalStateException("Incomplete startup order: expected " + ServerType.values().length
                + " servers but got " + startupOrder);
        }

        Set<ServerType> verified = new HashSet<>();
        for (ServerType serverType : startupOrder) {
            for (ServerType dependency : dependencyGraph.getDependencies(serverType)) {
                if (!verified.contains(dependency)) {
                    throw new IllegalStateException("Dependency not ready before " + serverType.getName()
                        + ": " + dependency.getName() + ", startupOrder=" + startupOrder);
                }
            }
            if (stateManager.getServerBean(serverType) == null) {
                throw new IllegalStateException("Server bean missing for " + serverType.getName()
                    + ", startupOrder=" + startupOrder);
            }
            verified.add(serverType);
            LOGGER.info("Server ready in startup order: {} (port {})", serverType.getName(), serverType.getPort());
        }
        LOGGER.info("All {} core servers verified in dependency order", verified.size());
    }
}
