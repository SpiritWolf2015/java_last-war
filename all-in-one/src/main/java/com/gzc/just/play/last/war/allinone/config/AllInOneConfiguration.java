package com.gzc.just.play.last.war.allinone.config;

import com.gzc.just.play.last.war.allinone.bootstrap.AllInOneRuntimeComponent;
import com.gzc.just.play.last.war.allinone.listener.AllInOneStartupListener;
import com.gzc.just.play.last.war.allinone.orchestration.ServerDependencyGraph;
import com.gzc.just.play.last.war.allinone.orchestration.ServerHealthChecker;
import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;

/**
 * all-in-one 编排层 4 个业务类的显式 bean 清单（8.2d-2-4b 子批）。
 *
 * <p>4 个类均无 {@code @Conditional} / {@code @Profile}；由
 * {@code AllInOneRuntimeBootstrap} 显式构造并按拓扑序接线，
 * 生命周期回调收敛为装配入口显式调用，SHALL NOT 引入双轨入口。
 */
public class AllInOneConfiguration {

    private final AllInOneRuntimeComponent component = AllInOneRuntimeComponent.create();

    /** 构造服务依赖图。 */
    public ServerDependencyGraph serverDependencyGraph() {
        return new ServerDependencyGraph();
    }

    /** 构造服务状态管理器。 */
    public ServerStateManager serverStateManager() {
        return component.serverStateManager();
    }

    /** 构造服务健康检查器。 */
    public ServerHealthChecker serverHealthChecker() {
        return new ServerHealthChecker();
    }

    /** 构造启动监听器，注入依赖图与状态管理器。 */
    public AllInOneStartupListener allInOneStartupListener(ServerDependencyGraph dependencyGraph,
        ServerStateManager stateManager) {
        return new AllInOneStartupListener(dependencyGraph, stateManager);
    }
}
