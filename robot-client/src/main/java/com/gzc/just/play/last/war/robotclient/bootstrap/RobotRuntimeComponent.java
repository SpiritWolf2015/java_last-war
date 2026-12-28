package com.gzc.just.play.last.war.robotclient.bootstrap;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.config.RobotConfigApplier;

/**
 * 进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 启动壳只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface RobotRuntimeComponent {

    /** 获取由图构造的 NacosServiceRegistry。 */
    NacosServiceRegistry nacosServiceRegistry();

    /** 获取由图构造的 ServerConfigXml。 */
    ServerConfigXml serverConfigXml();

    /** 获取由图构造的 RobotConfigApplier。 */
    RobotConfigApplier robotConfigApplier();

    /** 获取由图构造的 RobotClientProperties。 */
    RobotClientProperties robotClientProperties();

    /** 获取由图构造的 NacosServiceWatcher。 */
    NacosServiceWatcher nacosServiceWatcher();

    /** 获取由图构造的 RobotClientManager。 */
    RobotClientManager robotClientManager();

    /** 获取由图构造的 RobotRuntimeBootstrap。 */
    RobotRuntimeBootstrap robotRuntimeBootstrap();

    /** 由图构造的静态工厂入口。 */
    static RobotRuntimeComponent create() {
        return DaggerRobotRuntimeComponent.create();
    }
}
