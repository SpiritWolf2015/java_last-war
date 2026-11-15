package com.gzc.just.play.last.war.balanceserver.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import com.gzc.just.play.last.war.balanceserver.BalanceNettyServer;
import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceProcessGraphEntry;
import com.gzc.just.play.last.war.balanceserver.handler.BalanceLoginHandler;
import com.gzc.just.play.last.war.balanceserver.handler.HealthCheckHandler;
import com.gzc.just.play.last.war.balanceserver.handler.LoadBalanceHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerListHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服启动壳的显式 bean 清单：替代业务类上的构造型注解扫描。
 *
 * <p>{@code ServerManager} 由编译期 DI 图构造，这里只把图持有的实例登记给 Spring，
 * 供 handler 与框架注册链路注入；SHALL NOT 在壳内另行 {@code new} 业务对象。
 * bean 名沿用历史显式名，避免启动壳按名反查失效。
 *
 * <p>4 个依赖 {@code ServerManager} 的 handler 参数 SHALL 带 {@code @Lazy}：
 * {@code ServerManager} 由图入口持有，而图入口构造又需要收集包含这些 handler 的
 * {@code List<SimpleMessageHandler>}，直接注入会形成 Spring 禁止的循环依赖
 * （8.2c-8b 启动冒烟实证：{@code BeanCurrentlyInCreationException}）。
 */
@Configuration
public class BalanceServerConfiguration {

    /**
     * 登记由图持有的服务器管理器。
     *
     * @param graphEntry 平衡服图入口
     * @return 图持有的服务器管理器单例
     */
    @Bean("balance-serverManager")
    public ServerManager serverManager(BalanceProcessGraphEntry graphEntry) {
        return graphEntry.getServerManager();
    }

    /**
     * 构造 Netty 服务器，端口配置由启动壳注入。
     *
     * @param port 监听端口
     * @param host 监听地址
     * @return 平衡服 Netty 服务器
     */
    @Bean("balanceNettyServer")
    public BalanceNettyServer balanceNettyServer(
        @Value("${balance.server.port:7001}") int port,
        @Value("${balance.server.host:127.0.0.1}") String host) {
        return new BalanceNettyServer(port, host);
    }

    /**
     * 构造登录处理器。
     *
     * @param gateTokenService Gate 令牌服务
     * @param serviceDiscovery Nacos 服务发现客户端
     * @param ttlSeconds 令牌有效期（秒）
     * @param nacosWaitTimeoutMs 等待 tcpReady 实例的超时（毫秒）
     * @return 登录处理器
     */
    @Bean
    public BalanceLoginHandler balanceLoginHandler(GateTokenService gateTokenService,
        ServiceDiscovery serviceDiscovery,
        @Value("${gate.token.ttl-seconds:60}") long ttlSeconds,
        @Value("${lastwar.nacos.wait-timeout-ms:60000}") long nacosWaitTimeoutMs) {
        return new BalanceLoginHandler(gateTokenService, serviceDiscovery, ttlSeconds, nacosWaitTimeoutMs);
    }

    /**
     * 构造健康检查处理器。
     *
     * @param serverManager 服务器管理器
     * @return 健康检查处理器
     */
    @Bean("balance-healthCheckHandler")
    public HealthCheckHandler healthCheckHandler(@Lazy ServerManager serverManager) {
        return new HealthCheckHandler(serverManager);
    }

    /**
     * 构造负载均衡处理器。
     *
     * @param serverManager 服务器管理器
     * @return 负载均衡处理器
     */
    @Bean("balance-loadBalanceHandler")
    public LoadBalanceHandler loadBalanceHandler(@Lazy ServerManager serverManager) {
        return new LoadBalanceHandler(serverManager);
    }

    /**
     * 构造服务器列表处理器。
     *
     * @param serverManager 服务器管理器
     * @return 服务器列表处理器
     */
    @Bean("balance-serverListHandler")
    public ServerListHandler serverListHandler(@Lazy ServerManager serverManager) {
        return new ServerListHandler(serverManager);
    }

    /**
     * 构造服务器状态处理器。
     *
     * @param serverManager 服务器管理器
     * @return 服务器状态处理器
     */
    @Bean("balance-serverStatusHandler")
    public ServerStatusHandler serverStatusHandler(@Lazy ServerManager serverManager) {
        return new ServerStatusHandler(serverManager);
    }
}
