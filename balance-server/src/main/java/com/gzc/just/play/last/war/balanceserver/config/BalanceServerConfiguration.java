package com.gzc.just.play.last.war.balanceserver.config;

import com.gzc.just.play.last.war.balanceserver.BalanceNettyServer;
import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceProcessGraphEntry;
import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.balanceserver.handler.BalanceLoginHandler;
import com.gzc.just.play.last.war.balanceserver.handler.HealthCheckHandler;
import com.gzc.just.play.last.war.balanceserver.handler.LoadBalanceHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerListHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服启动壳的显式工厂清单：替代业务类上的构造型注解扫描。
 *
 * <p>{@code ServerManager} 由编译期 DI 图构造；装配器先显式调用图入口初始化、取回图持有的
 * {@code ServerManager}，再构造 4 个依赖它的 handler，从而打破「图入口需要 handler 集合、
 * handler 又需要图里的 ServerManager」的循环（原 Spring 用 {@code @Lazy} 绕行，现已不需要）。
 * SHALL NOT 在壳内另行 {@code new} 第二个 ServerManager。
 */
public class BalanceServerConfiguration {

    /**
     * 登记由图持有的服务器管理器。
     *
     * @param graphEntry 平衡服图入口
     * @return 图持有的服务器管理器单例
     */
    public ServerManager serverManager(BalanceProcessGraphEntry graphEntry) {
        return graphEntry.getServerManager();
    }

    /**
     * 构造 Netty 服务器，端口与地址由启动壳经 {@code configure} 显式注入。
     *
     * @return 平衡服 Netty 服务器
     */
    public BalanceNettyServer balanceNettyServer() {
        return new BalanceNettyServer();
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
    public BalanceLoginHandler balanceLoginHandler(GateTokenService gateTokenService,
        ServiceDiscovery serviceDiscovery,
         long ttlSeconds,
         long nacosWaitTimeoutMs) {
        return new BalanceLoginHandler(gateTokenService, serviceDiscovery, ttlSeconds, nacosWaitTimeoutMs);
    }

    /**
     * 构造健康检查处理器。
     *
     * @param serverManager 服务器管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     * @return 健康检查处理器
     */
    public HealthCheckHandler healthCheckHandler( ServerManager serverManager, GlobalActorCommandSink commandSink) {
        return new HealthCheckHandler(serverManager, commandSink);
    }

    /**
     * 构造负载均衡处理器。
     *
     * @param serverManager 服务器管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     * @return 负载均衡处理器
     */
    public LoadBalanceHandler loadBalanceHandler( ServerManager serverManager, GlobalActorCommandSink commandSink) {
        return new LoadBalanceHandler(serverManager, commandSink);
    }

    /**
     * 构造服务器列表处理器。
     *
     * @param serverManager 服务器管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     * @return 服务器列表处理器
     */
    public ServerListHandler serverListHandler( ServerManager serverManager, GlobalActorCommandSink commandSink) {
        return new ServerListHandler(serverManager, commandSink);
    }

    /**
     * 构造服务器状态处理器。
     *
     * @param serverManager 服务器管理器
     * @param commandSink 进程全局 actor 命令投递窄接口
     * @return 服务器状态处理器
     */
    public ServerStatusHandler serverStatusHandler( ServerManager serverManager, GlobalActorCommandSink commandSink) {
        return new ServerStatusHandler(serverManager, commandSink);
    }
}
