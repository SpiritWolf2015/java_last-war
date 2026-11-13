package com.gzc.just.play.last.war.gateserver.di;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;

/**
 * 网关服进程级单例的显式集合：由启动壳在构造期一次性打包，
 * 经 {@code @BindsInstance} 进入编译期 DI 图。
 *
 * <p>沿用批次 7 的 seed 过渡态：业务类注解清除留 8.2d，本轮先把连接基础设施对象与
 * 现有进程级连接组件显式列出。gate pom 未声明 lombok，故用显式构造器与 getter 代替模板的
 * {@code @Getter @RequiredArgsConstructor}；语义与 scene / balance / login / robot 模板一致。
 * SHALL NOT 提供按类型查询的全局入口，SHALL NOT 在装配期回填字段。
 */
public final class GateProcessSingletonSeed {

    private final ServerConnectionManager serverConnectionManager;

    private final GateServerConnector gateServerConnector;

    /**
     * 构造进程级单例显式集合。
     *
     * @param serverConnectionManager GateServer 角色专属的服务器间连接管理器
     * @param gateServerConnector GateServer 到其它服务器的连接组件
     */
    public GateProcessSingletonSeed(ServerConnectionManager serverConnectionManager,
        GateServerConnector gateServerConnector) {
        this.serverConnectionManager = serverConnectionManager;
        this.gateServerConnector = gateServerConnector;
    }

    /**
     * 获取 GateServer 角色专属的服务器间连接管理器。
     *
     * @return 服务器间连接管理器
     */
    public ServerConnectionManager getServerConnectionManager() {
        return serverConnectionManager;
    }

    /**
     * 获取 GateServer 连接组件。
     *
     * @return GateServer 连接组件
     */
    public GateServerConnector getGateServerConnector() {
        return gateServerConnector;
    }
}
