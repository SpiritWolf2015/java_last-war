package com.gzc.just.play.last.war.centralserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.connection.SharedServerConnectionEventLoopGroup;

/**
 * CentralServer 角色专属的 {@link ServerConnectionManager} 实例。
 *
 * 一个实例只服务一个本地服务器角色：连接 / 状态机 / 心跳目标 / 服务器间消息处理器
 * 都不与其它角色共享。all-in-one 下各角色的 bean 共存（名称互不相同），
 * 事件循环组复用进程级共享的 {@link SharedServerConnectionEventLoopGroup}，避免线程数成倍膨胀。
 */
@Configuration
public class CentralConnectionManagerConfig {

    public static final String BEAN_NAME = "centralConnectionManager";

    @Bean(BEAN_NAME)
    public ServerConnectionManager centralConnectionManager(SharedServerConnectionEventLoopGroup sharedEventLoopGroup) {
        return new ServerConnectionManager("central", sharedEventLoopGroup.getGroup());
    }
}
