package com.gzc.just.play.last.war.robotclient.config;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.bootstrap.RobotProcessGraphEntry;

/**
 * 机器人客户端 图入口的显式 bean 清单（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本配置类的 {@code @Bean} 替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 构造器依赖由装配入口显式传参，{@code initializeGraph()} / {@code shutdownGraph()}
 * 由 {@code RobotRuntimeBootstrap} 显式调用，SHALL NOT 依赖容器回调。
 *
 * <p>历史（原 Spring）：{@code RobotClientManager} 参数曾需 {@code @Lazy}：它字段注入 {@code MessageHandlerScanner}，
 * 而后者依赖聚合全部图入口的 {@code explicitHandlerCollection}，直接注入会形成
 * Spring 禁止的循环依赖（8.2c-8b 启动冒烟实证第二轮：{@code BeanCurrentlyInCreationException}）。
 */
public class RobotGraphEntryConfiguration {

    /** 构造本服图入口。 */
    public RobotProcessGraphEntry robotProcessGraphEntry(
            RobotClientProperties properties, NacosServiceWatcher nacosServiceWatcher,
             RobotClientManager robotClientManager) {
        return new RobotProcessGraphEntry(properties, nacosServiceWatcher, robotClientManager);
    }
}
