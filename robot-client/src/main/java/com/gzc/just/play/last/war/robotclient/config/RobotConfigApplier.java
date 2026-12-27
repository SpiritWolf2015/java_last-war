package com.gzc.just.play.last.war.robotclient.config;

import javax.inject.Inject;
import javax.inject.Singleton;

import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.RobotDefaultConfig;

/**
 * 机器人客户端配置装配（ProcessService）：把 {@code robot.client.*} 全部配置值从
 * {@link ServerConfig} 快照注入 {@link RobotClientProperties}。
 *
 * <p>缺失键 SHALL 回退到显式声明的默认值；本类 SHALL NOT 触网、SHALL NOT 构建 Dagger 图、
 * SHALL NOT 用 static 方法或引入第二套配置入口。
 */
@Singleton
public class RobotConfigApplier implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public RobotConfigApplier() {
    }

    private final ServerConfigXml configXml = StartupComponent.create().serverConfigXml();

    /**
     * 把配置快照中的值注入配置值对象。
     *
     * @param config 启动配置快照
     * @param properties 待注入的配置值对象
     */
    public void apply(ServerConfig config, RobotClientProperties properties) {
        properties.setEnabled(configXml.boolConfig(config, "robot.client.enabled", true));
        properties.setMaxRobots(configXml.intConfig(config, "robot.client.max-robots", 50));
        properties.setInitialCount(configXml.intConfig(config, "robot.client.initial-count", 0));
        properties.setInitialRobotId(configXml.longConfig(config, "robot.client.initial-robot-id", 10000L));
        properties.setServiceWaitTimeoutMs(
            configXml.intConfig(config, "robot.client.service-wait-timeout-ms", 60000));
        properties.setHeartbeatInterval(
            configXml.longConfig(config, "robot.client.heartbeat-interval-ms", 10000L));
        properties.setReconnectInterval(
            configXml.longConfig(config, "robot.client.reconnect-interval-ms", 5000L));

        properties.getLoginServer().setHost(
            configXml.textConfig(config, "robot.client.login-server-host", "127.0.0.1"));
        properties.getLoginServer().setPort(
            configXml.intConfig(config, "robot.client.login-server-port", 31001));
        properties.getGateServer().setHost(
            configXml.textConfig(config, "robot.client.gate-server-host", "127.0.0.1"));
        properties.getGateServer().setPort(
            configXml.intConfig(config, "robot.client.gate-server-port", 40001));

        RobotDefaultConfig defaults = properties.getRobotDefault();
        defaults.setUsernamePrefix(
            configXml.textConfig(config, "robot.client.default.username-prefix", "test_robot"));
        defaults.setPassword(
            configXml.textConfig(config, "robot.client.default.password", "123456"));
        defaults.setNicknamePrefix(
            configXml.textConfig(config, "robot.client.default.nickname-prefix", "TestRobot"));
        defaults.setSex(configXml.intConfig(config, "robot.client.default.sex", 1));
        defaults.setHeaderId(configXml.intConfig(config, "robot.client.default.header-id", 1));
        defaults.setPlatformId(configXml.intConfig(config, "robot.client.default.platform-id", 0));
    }
}
