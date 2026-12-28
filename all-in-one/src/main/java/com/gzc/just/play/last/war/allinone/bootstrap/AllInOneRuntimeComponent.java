package com.gzc.just.play.last.war.allinone.bootstrap;

import javax.inject.Singleton;

import dagger.Component;

import com.gzc.just.play.last.war.allinone.orchestration.ServerStateManager;
import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceRuntimeBootstrap;
import com.gzc.just.play.last.war.centralserver.bootstrap.CentralRuntimeBootstrap;
import com.gzc.just.play.last.war.common.config.DeploymentModeFactory;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.gateserver.bootstrap.GateRuntimeBootstrap;
import com.gzc.just.play.last.war.loginserver.bootstrap.LoginRuntimeBootstrap;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.config.RobotConfigApplier;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneRuntimeBootstrap;

/**
 * 进程级显式工厂的编译期子图：由 {@code @Inject} 构造器构造，
 * 启动壳只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface AllInOneRuntimeComponent {

    /** 获取由图构造的 DeploymentModeFactory。 */
    DeploymentModeFactory deploymentModeFactory();

    /** 获取由图构造的 BalanceRuntimeBootstrap。 */
    BalanceRuntimeBootstrap balanceRuntimeBootstrap();

    /** 获取由图构造的 CentralRuntimeBootstrap。 */
    CentralRuntimeBootstrap centralRuntimeBootstrap();

    /** 获取由图构造的 GateRuntimeBootstrap。 */
    GateRuntimeBootstrap gateRuntimeBootstrap();

    /** 获取由图构造的 SceneRuntimeBootstrap。 */
    SceneRuntimeBootstrap sceneRuntimeBootstrap();

    /** 获取由图构造的 LoginRuntimeBootstrap。 */
    LoginRuntimeBootstrap loginRuntimeBootstrap();

    /** 获取由图构造的 RobotClientProperties。 */
    RobotClientProperties robotClientProperties();

    /** 获取由图构造的 RobotConfigApplier。 */
    RobotConfigApplier robotConfigApplier();

    /** 获取由图构造的 RobotClientManager。 */
    RobotClientManager robotClientManager();

    /** 获取由图构造的 ServerConfigXml。 */
    ServerConfigXml serverConfigXml();

    /** 获取由图构造的 ServerStateManager。 */
    ServerStateManager serverStateManager();

    /** 获取由图构造的 AllInOneRuntimeBootstrap。 */
    AllInOneRuntimeBootstrap allInOneRuntimeBootstrap();

    /** 由图构造的静态工厂入口。 */
    static AllInOneRuntimeComponent create() {
        return DaggerAllInOneRuntimeComponent.create();
    }
}
