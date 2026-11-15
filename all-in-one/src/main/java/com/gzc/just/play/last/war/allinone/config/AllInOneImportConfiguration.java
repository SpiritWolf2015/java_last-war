package com.gzc.just.play.last.war.allinone.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * all-in-one 各模块显式 bean 清单配置类的唯一 {@code @Import} 装配点（8.2c-8b-1c-A）。
 *
 * <p>把 8.2d 以来各模块新建的显式 bean 清单 / 图入口配置类集中显式导入，
 * 为 8.2c-8b-1d 收窄 {@code @ComponentScan} 做准备：收窄后这些配置类不再依赖组件扫描即可注册。
 * 当前 {@code @ComponentScan} 仍扫描 8 个包，Spring 对同一配置类按类名去重，SHALL NOT 出现双轨入口。
 *
 * <p>本清单 SHALL 只收录类级别无 {@code @Conditional} / {@code @Profile} 的显式 bean 清单配置类；
 * common.share.* 的自动配置类、带条件的 {@code RedisConfig} / {@code DataSourceConfig} 等
 * 留 8.2c-8b-1c-B 与收窄扫描同批处理，SHALL NOT 因 {@code @Import} 改变
 * {@code @ConditionalOnMissingBean} 的解析顺序。
 */
@Configuration
@Import({
    // common 显式装配点
    com.gzc.just.play.last.war.common.di.ExplicitCollectionConfig.class,
    // balance-server
    com.gzc.just.play.last.war.balanceserver.config.BalanceGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.balanceserver.config.BalanceServerConfiguration.class,
    // gate-server
    com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig.class,
    com.gzc.just.play.last.war.gateserver.config.GateGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.gateserver.config.GateServerConfiguration.class,
    // login-server
    com.gzc.just.play.last.war.loginserver.config.LoginGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.loginserver.config.LoginServerConfiguration.class,
    com.gzc.just.play.last.war.loginserver.config.SDKConfig.class,
    // robot-client
    com.gzc.just.play.last.war.robotclient.config.RobotGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.robotclient.config.RobotServerConfiguration.class,
    // scene-server
    com.gzc.just.play.last.war.sceneserver.config.PerformanceConfig.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneHandlerConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneMiscConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneRuntimeConfiguration.class,
    com.gzc.just.play.last.war.sceneserver.config.SceneServiceConfiguration.class,
    // central-server
    com.gzc.just.play.last.war.centralserver.config.CentralBattleConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralConnectionManagerConfig.class,
    com.gzc.just.play.last.war.centralserver.config.CentralGraphEntryConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralHandlerConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralMiscConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralNettyConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.CentralServerConfig.class,
    com.gzc.just.play.last.war.centralserver.config.CentralServiceConfiguration.class,
    com.gzc.just.play.last.war.centralserver.config.SecurityConfig.class,
    // all-in-one
    com.gzc.just.play.last.war.allinone.config.AllInOneConfiguration.class,
    com.gzc.just.play.last.war.allinone.robot.AllInOneRobotConfig.class
})
public class AllInOneImportConfiguration {
}
