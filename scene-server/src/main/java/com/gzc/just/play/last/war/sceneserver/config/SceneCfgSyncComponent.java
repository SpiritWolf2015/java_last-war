package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Named;
import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.sceneserver.SceneNettyServerAccess;
import com.gzc.just.play.last.war.sceneserver.connection.SceneCfgSyncService;

/**
 * 配置同步服务的编译期子图：连接管理器、Netty 服务器与启动期配置值经 {@code @BindsInstance} 提供，
 * 启动壳只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface SceneCfgSyncComponent {

    /** 获取由图构造的配置同步服务。 */
    SceneCfgSyncService sceneCfgSyncService();

    /** 构建器：连接管理器、Netty 服务器与启动期配置值由装配入口提供。 */
    @Component.Builder
    interface Builder {
        /** 绑定 Scene 角色专属连接管理器。 */
        @BindsInstance
        Builder connectionManager(@Named(SceneConnectionManagerConfig.BEAN_NAME) ServerConnectionManager manager);

        /** 绑定 Scene 的 Netty 服务器。 */
        @BindsInstance
        Builder sceneNettyServer(SceneNettyServerAccess nettyServer);

        /** 绑定场景服 ID。 */
        @BindsInstance
        Builder sceneServerId(@Named("sceneServerId") int ssid);

        /** 绑定监听主机。 */
        @BindsInstance
        Builder sceneBindHost(@Named("sceneBindHost") String host);

        /** 绑定监听端口。 */
        @BindsInstance
        Builder sceneServerPort(@Named("sceneServerPort") int port);

        /** 绑定向 Gate 注册的密码。 */
        @BindsInstance
        Builder sceneServerPassword(@Named("sceneServerPassword") String password);

        /** 构建编译期子图。 */
        SceneCfgSyncComponent build();
    }

    /** 按启动期运行期值创建子图，供启动壳转发。 */
    static SceneCfgSyncComponent create(ServerConnectionManager connectionManager,
        SceneNettyServerAccess nettyServer, int ssid, String host, int port, String password) {
        return DaggerSceneCfgSyncComponent.builder()
            .connectionManager(connectionManager)
            .sceneNettyServer(nettyServer)
            .sceneServerId(ssid)
            .sceneBindHost(host)
            .sceneServerPort(port)
            .sceneServerPassword(password)
            .build();
    }
}
