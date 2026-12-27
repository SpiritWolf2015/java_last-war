package com.gzc.just.play.last.war.loginserver.bootstrap;

import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.di.CommonDeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.ExplicitCollectionConfig;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;
import com.gzc.just.play.last.war.loginserver.LoginNettyServer;
import com.gzc.just.play.last.war.loginserver.config.LoginGraphEntryConfiguration;
import com.gzc.just.play.last.war.loginserver.config.LoginServerConfiguration;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.handler.LoginMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.LogoutMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.PasswordResetHandler;
import com.gzc.just.play.last.war.loginserver.handler.RegisterMessageHandler;
import com.gzc.just.play.last.war.loginserver.handler.TokenValidationHandler;
import com.gzc.just.play.last.war.loginserver.sdk.SDKConnector;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服进程级显式装配入口：把配置、进程级单例、编译期 DI 图与网络监听按确定顺序接线。
 *
 * <p>启动壳 SHALL 只调用本类的 {@code start} 并注册关闭钩子；所有 init / close
 * 由本类按固定顺序显式调用，SHALL NOT 依赖容器生命周期事件。CLUSTER 形态由 {@code DeploymentModeFactory} 构造 MySQL / Redis 实现。
 */
@Singleton
public class LoginRuntimeBootstrap implements ProcessController {

    private final LoginRuntimeComponent component = LoginRuntimeComponent.create();

    /** 由图构造的默认实例。 */
    @Inject
    public LoginRuntimeBootstrap() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(LoginRuntimeBootstrap.class);

    private final LoginServerConfiguration beanFactory = new LoginServerConfiguration();

    private final LoginGraphEntryConfiguration graphEntryFactory = new LoginGraphEntryConfiguration();

    private final ExplicitCollectionConfig collectionConfig = new ExplicitCollectionConfig();

    private final ServerConfigXml configXml = component.serverConfigXml();

    private LoginProcessGraphEntry graphEntry;

    private LoginNettyServer nettyServer;

    private LoginMessageHandler loginMessageHandler;

    private SDKConnector sdkConnector;

    private NacosServiceDiscovery serviceDiscovery;

    private NacosServiceRegistry serviceRegistry;

    private MessageHandlerScanner messageHandlerScanner;

    /**
     * 按固定顺序完成运行时装配并拉起网络监听。
     *
     * @param config 启动配置快照
     * @param mode 部署形态
     */
    public void start(ServerConfig config, DeploymentMode mode) {
        LOGGER.info("Starting LoginServer runtime assembly, mode={}", mode);

        SDKConfig sdkConfig = component.sdkConfig();
        sdkConfig.init();
        AuthService authService = beanFactory.authService();
        authService.init();

        serviceDiscovery = new NacosServiceDiscovery();
        serviceDiscovery.configure(config);
        serviceRegistry = component.nacosServiceRegistry();
        serviceRegistry.configure(config);

        LoginMessageHandler loginHandler = beanFactory.loginMessageHandler();
        LogoutMessageHandler logoutHandler = beanFactory.logoutMessageHandler();
        PasswordResetHandler passwordResetHandler = beanFactory.passwordResetHandler();
        RegisterMessageHandler registerHandler = beanFactory.registerMessageHandler();
        TokenValidationHandler tokenHandler = beanFactory.tokenValidationHandler();

        long waitTimeoutMs = configXml.longConfig(config, "lastwar.nacos.wait-timeout-ms", 60000L);
        loginHandler.configure(authService, serviceDiscovery, waitTimeoutMs);
        logoutHandler.configure(authService);
        passwordResetHandler.configure(authService);
        registerHandler.configure(authService);
        tokenHandler.configure(authService);
        loginMessageHandler = loginHandler;

        sdkConnector = beanFactory.sdkConnector();
        sdkConnector.configure(sdkConfig);
        sdkConnector.init();

        List<SimpleMessageHandler> handlers = List.of(
            loginHandler, logoutHandler, passwordResetHandler, registerHandler, tokenHandler);
        graphEntry = graphEntryFactory.loginProcessGraphEntry(
            sdkConfig, serviceDiscovery, authService, handlers);
        graphEntry.initializeGraph();

        loginHandler.setGlobalActor(graphEntry.getGlobalActor());
        logoutHandler.setGlobalActor(graphEntry.getGlobalActor());
        passwordResetHandler.setGlobalActor(graphEntry.getGlobalActor());
        registerHandler.setGlobalActor(graphEntry.getGlobalActor());
        tokenHandler.setGlobalActor(graphEntry.getGlobalActor());

        ExplicitHandlerCollection handlerCollection =
            collectionConfig.explicitHandlerCollection(List.of(graphEntry));
        MessageHandlerRegistry registry = collectionConfig.messageHandlerRegistry(handlerCollection);
        messageHandlerScanner = collectionConfig.messageHandlerScanner(registry);
        messageHandlerScanner.scanAndRegister();

        ExplicitDeserializerConfigCollection deserializerCollection =
            collectionConfig.explicitDeserializerConfigCollection(
                List.of(new CommonDeserializerConfigContribution(), graphEntry));
        MessageDeserializerScanner deserializerScanner =
            collectionConfig.messageDeserializerScanner(deserializerCollection);

        int port = configXml.intConfig(config, "login.server.port", 31001);
        String host = configXml.serverBindHost(config, "login.server.host");
        nettyServer = beanFactory.loginNettyServer();
        nettyServer.configure(config, port, host, messageHandlerScanner, deserializerScanner, serviceRegistry);
        nettyServer.start();
        LOGGER.info("LoginServer runtime assembly completed, port={}, host={}", port, host);
    }

    /** 按启动的逆序显式关闭全部已接线组件。 */
    public void close() {
        LOGGER.info("Stopping LoginServer runtime assembly");
        if (nettyServer != null) {
            nettyServer.stop();
        }
        if (graphEntry != null) {
            graphEntry.shutdownGraph();
        }
        if (loginMessageHandler != null) {
            loginMessageHandler.shutdownBsAddrExecutor();
        }
        if (sdkConnector != null) {
            sdkConnector.destroy();
        }
        if (serviceDiscovery != null) {
            serviceDiscovery.close();
        }
        if (serviceRegistry != null) {
            serviceRegistry.close();
        }
        LOGGER.info("LoginServer runtime assembly stopped");
    }

    /** 查询图入口，供装配门禁断言使用。 */
    LoginProcessGraphEntry getGraphEntry() {
        return graphEntry;
    }

    /** 查询 Netty 服务器，供装配门禁断言使用。 */
    LoginNettyServer getNettyServer() {
        return nettyServer;
    }
}
