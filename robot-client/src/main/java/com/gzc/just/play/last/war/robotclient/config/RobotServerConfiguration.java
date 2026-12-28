package com.gzc.just.play.last.war.robotclient.config;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.bootstrap.RobotRuntimeComponent;

/**
 * 机器人客户端进程级管理器的显式 bean 清单（8.2d-2-2c 子批）。
 *
 * <p>3 个类由本配置类显式构造；字段上的 {@code @Inject} 由装配入口经
 * {@code configure(...)} 显式注入，SHALL NOT 引入双轨入口。
 *
 * <p>{@code RobotClientProperties} 的全部配置值由 {@code RobotConfigApplier} 从
 * {@code ServerConfig.xml} 快照精确注入，{@code RobotRuntimeBootstrap.start()} 只做单行委托。
 */
public class RobotServerConfiguration {

    private final RobotRuntimeComponent component = RobotRuntimeComponent.create();

    /** 构造机器人客户端配置值对象（字段由装配入口显式注入）。 */
    public RobotClientProperties robotClientProperties() {
        return component.robotClientProperties();
    }

    /** 构造 Nacos 服务监听器。 */
    public NacosServiceWatcher nacosServiceWatcher() {
        return component.nacosServiceWatcher();
    }

    /** 构造机器人客户端管理器。 */
    public RobotClientManager robotClientManager() {
        return component.robotClientManager();
    }
}
