package com.gzc.just.play.last.war.loginserver.bootstrap;

import java.util.List;
import java.util.Set;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.HandlerCollectionContribution;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.loginserver.config.LoginServerDeserializerConfig;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.di.DaggerLoginRootComponent;
import com.gzc.just.play.last.war.loginserver.di.LoginProcessSingletonSeed;
import com.gzc.just.play.last.war.loginserver.di.LoginRootComponent;
import com.gzc.just.play.last.war.loginserver.global.LoginGlobalActorRuntime;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服启动壳的图入口：在 Spring 容器装配完成后一次性构建编译期 DI 图并启动全局 actor。
 *
 * <p>沿用批次 7 的 seed 过渡态：由启动壳把配置值、外部客户端对象与现有进程级对象一次性传入图，
 * 业务类注解清除留 8.2d。TCP bind 与 Nacos 注册仍由 {@code VirtualThreadNettyServer}
 * 既有流程承担，本类不重复拉起；SHALL NOT 向图传入 {@code ApplicationContext}，
 * SHALL NOT 容器反查。
 *
 * <p><b>执行器归属裁定（批次 8.2c-3）</b>：{@code login-sdk}（{@code SDKConnector}）与
 * {@code login-bsaddr}（{@code LoginMessageHandler}）保留为各自的纯 I/O 回调虚拟线程，
 * 对齐 C++ LoginServer「单主线程 + 1 条 SDK 异步 I/O 线程」；二者 SHALL NOT 收进本全局
 * actor（BS 地址下发等待 Nacos 最长 60s，串行化会停摆主循环），SHALL NOT 持有业务状态。
 * 本类 SHALL NOT 持有 {@code ExecutorService} / {@code SDKConnector}，也不改两个 executor 的代码。
 *
 * <p><b>8.2b-2b</b>：实现 {@link HandlerCollectionContribution}，把启动壳收集的处理器集合经
 * {@code @BindsInstance} 传入图，再把图暴露的集合贡献给 common 唯一装配点。
 */
@Component
public class LoginProcessGraphEntry implements HandlerCollectionContribution, DeserializerConfigContribution {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoginProcessGraphEntry.class);

    private final SDKConfig sdkConfig;

    private final ServiceDiscovery serviceDiscovery;

    private final AuthService authService;

    private final List<SimpleMessageHandler> springHandlers;

    private LoginGlobalActorRuntime globalActor;

    private Set<SimpleMessageHandler> handlers = Set.of();

    /**
     * 构造图入口。
     *
     * @param sdkConfig SDK 平台配置值对象
     * @param serviceDiscovery Nacos 服务发现客户端
     * @param authService 登录服业务状态中心
     * @param springHandlers 启动壳收集的处理器集合（8.2b-2b 过渡态）
     */
    public LoginProcessGraphEntry(SDKConfig sdkConfig, ServiceDiscovery serviceDiscovery,
        AuthService authService, List<SimpleMessageHandler> springHandlers) {
        this.sdkConfig = sdkConfig;
        this.serviceDiscovery = serviceDiscovery;
        this.authService = authService;
        this.springHandlers = springHandlers;
    }

    /** 构建根组件并启动全局 actor。 */
    @PostConstruct
    public void initializeGraph() {
        LoginProcessSingletonSeed seed = new LoginProcessSingletonSeed(sdkConfig, serviceDiscovery, authService);
        LoginRootComponent component = DaggerLoginRootComponent.builder()
            .singletonSeed(seed)
            .springHandlers(springHandlers)
            .build();
        globalActor = component.globalActor();
        handlers = component.handlers();
        globalActor.start();
        LOGGER.info("Login process graph initialized: authService={}, globalActor={}, handlers={}",
            component.authService().getClass().getSimpleName(), globalActor.getClass().getSimpleName(),
            handlers.size());
    }

    /** 停止全局 actor。 */
    @PreDestroy
    public void shutdownGraph() {
        if (globalActor != null) {
            globalActor.shutdown();
        }
        handlers = Set.of();
    }

    /**
     * 查询当前由图持有的全局 actor。
     *
     * @return 全局 actor，图未初始化时返回 null
     */
    LoginGlobalActorRuntime getGlobalActor() {
        return globalActor;
    }

    @Override
    public Set<SimpleMessageHandler> handlers() {
        return handlers;
    }

    /** 贡献本服的反序列化配置源（8.2d-2-4c，替代 @Component 扫描）。 */
    @Override
    public Set<DeserializerConfigSource> configs() {
        return Set.of(new LoginServerDeserializerConfig());
    }
}
