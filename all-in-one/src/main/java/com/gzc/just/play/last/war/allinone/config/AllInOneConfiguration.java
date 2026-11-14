package com.gzc.just.play.last.war.allinone.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.allinone.listener.AllInOneStartupListener;
import com.gzc.just.play.last.war.allinone.orchestration.ServerDependencyGraph;
import com.gzc.just.play.last.war.allinone.orchestration.ServerHealthChecker;
import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;

/**
 * all-in-one 编排层 4 个业务类的显式 bean 清单（8.2d-2-4b 子批）。
 *
 * <p>4 个类均无 {@code @Conditional} / {@code @Profile}；带参构造器由
 * {@code @Bean} 方法参数注入，{@code @Autowired} 字段（含
 * {@code ServerStateManager} 的 {@code ApplicationContext} 按名查找）仍由 Spring 对
 * {@code @Bean} 返回对象处理，SHALL NOT 引入双轨入口。
 */
@Configuration
public class AllInOneConfiguration {

    /** 构造服务依赖图。 */
    @Bean
    public ServerDependencyGraph serverDependencyGraph() {
        return new ServerDependencyGraph();
    }

    /** 构造服务状态管理器（{@code ApplicationContext} 由容器注入）。 */
    @Bean
    public ServerStateManager serverStateManager() {
        return new ServerStateManager();
    }

    /** 构造服务健康检查器。 */
    @Bean
    public ServerHealthChecker serverHealthChecker() {
        return new ServerHealthChecker();
    }

    /** 构造启动监听器，注入依赖图与状态管理器。 */
    @Bean
    public AllInOneStartupListener allInOneStartupListener(ServerDependencyGraph dependencyGraph,
        ServerStateManager stateManager) {
        return new AllInOneStartupListener(dependencyGraph, stateManager);
    }
}
