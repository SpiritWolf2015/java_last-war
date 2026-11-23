package com.gzc.just.play.last.war.robotclient.config;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;

/**
 * 机器人客户端进程级管理器的显式 bean 清单（8.2d-2-2c 子批）。
 *
 * <p>3 个类的 {@code @Component} 已清除，改由本配置类显式构造；
 * 去 Spring 后 {@code @Autowired} 字段由装配入口经 {@code configure(...)} 显式注入，
 * SHALL NOT 引入双轨入口。
 *
 * <p>{@code RobotClientProperties} 的配置值由 {@code RobotRuntimeBootstrap} 从
 * {@code ServerConfig.xml} 显式读取并注入；完整 {@code robot.client.*} 配置值精确化
 * 登记后续 change（见决策 11）。
 */
public class RobotServerConfiguration {

    /** 构造机器人客户端配置值对象（配置绑定由 BPP 处理）。 */
    public RobotClientProperties robotClientProperties() {
        return new RobotClientProperties();
    }

    /** 构造 Nacos 服务监听器。 */
    public NacosServiceWatcher nacosServiceWatcher() {
        return new NacosServiceWatcher();
    }

    /** 构造机器人客户端管理器。 */
    public RobotClientManager robotClientManager() {
        return new RobotClientManager();
    }
}
