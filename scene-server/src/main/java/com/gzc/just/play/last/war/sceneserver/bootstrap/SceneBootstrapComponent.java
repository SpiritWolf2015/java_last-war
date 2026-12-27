package com.gzc.just.play.last.war.sceneserver.bootstrap;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;

/**
 * 场景服进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface SceneBootstrapComponent {

    /** 获取由图构造的 NacosServiceRegistry。 */
    NacosServiceRegistry nacosServiceRegistry();

    /** 获取由图构造的 SceneFunctionSwitchManager。 */
    SceneFunctionSwitchManager sceneFunctionSwitchManager();

    /** 获取由图构造的 ServerConfigXml。 */
    ServerConfigXml serverConfigXml();

    /** 由图构造的静态工厂入口。 */
    static SceneBootstrapComponent create() {
        return DaggerSceneBootstrapComponent.create();
    }
}
