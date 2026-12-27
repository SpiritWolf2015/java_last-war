package com.gzc.just.play.last.war.common.config;

import javax.inject.Singleton;

import dagger.Component;

/**
 * 手写启动壳的编译期子图：3 个 common 启动对象由 {@code @Inject} 构造，
 * Application 只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface StartupComponent {

    /** 获取由图构造的 ServerStartup。 */
    ServerStartup serverStartup();

    /** 获取由图构造的 DeploymentModeFactory。 */
    DeploymentModeFactory deploymentModeFactory();

    /** 获取由图构造的 ServerConfigXml。 */
    ServerConfigXml serverConfigXml();

    /** 由图构造的静态工厂入口。 */
    static StartupComponent create() {
        return DaggerStartupComponent.create();
    }
}
