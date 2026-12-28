package com.gzc.just.play.last.war.loginserver.bootstrap;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 启动壳只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface LoginRuntimeComponent {

    /** 获取由图构造的 NacosServiceRegistry。 */
    NacosServiceRegistry nacosServiceRegistry();

    /** 获取由图构造的 ServerConfigXml。 */
    ServerConfigXml serverConfigXml();

    /** 获取由图构造的 SDKConfig。 */
    SDKConfig sdkConfig();

    /** 获取由图构造的 AuthService。 */
    AuthService authService();

    /** 获取由图构造的 LoginRuntimeBootstrap。 */
    LoginRuntimeBootstrap loginRuntimeBootstrap();

    /** 由图构造的静态工厂入口。 */
    static LoginRuntimeComponent create() {
        return DaggerLoginRuntimeComponent.create();
    }
}
