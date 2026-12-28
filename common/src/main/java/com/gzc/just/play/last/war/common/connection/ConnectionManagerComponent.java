package com.gzc.just.play.last.war.common.connection;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;
import io.netty.channel.EventLoopGroup;

/**
 * 角色专属连接管理器的编译期子图：角色名与共享事件循环组经 {@code @BindsInstance} 提供，
 * 每次 provision 由图构造独立实例，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface ConnectionManagerComponent {

    /** 获取由图构造的角色专属连接管理器。 */
    ServerConnectionManager serverConnectionManager();

    /** 构建器：角色名与进程级共享事件循环组由装配入口提供。 */
    @Component.Builder
    interface Builder {

        /** 绑定服务器角色名。 */
        @BindsInstance
        Builder roleName(String roleName);

        /** 绑定进程级共享事件循环组。 */
        @BindsInstance
        Builder sharedWorkerGroup(EventLoopGroup group);

        /** 构建编译期子图。 */
        ConnectionManagerComponent build();
    }

    /** 按角色名与共享组创建子图，供各服角色专属配置转发。 */
    static ConnectionManagerComponent create(String roleName, EventLoopGroup group) {
        return DaggerConnectionManagerComponent.builder().roleName(roleName).sharedWorkerGroup(group).build();
    }
}
