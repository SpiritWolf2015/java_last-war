package com.gzc.just.play.last.war.robotclient.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.bootstrap.RobotProcessGraphEntry;

/**
 * 机器人客户端 图入口的显式 bean 清单（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本配置类的 {@code @Bean} 替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 构造器依赖由 {@code @Bean} 方法参数注入，字段上的 {@code @PostConstruct} / {@code @PreDestroy}
 * 仍由 Spring 对 {@code @Bean} 返回对象处理，SHALL NOT 引入双轨入口。
 */
@Configuration
public class RobotGraphEntryConfiguration {

    /** 构造本服图入口。 */
    @Bean
    public RobotProcessGraphEntry robotProcessGraphEntry(RobotClientProperties properties, NacosServiceWatcher nacosServiceWatcher,
            RobotClientManager robotClientManager) {
        return new RobotProcessGraphEntry(properties, nacosServiceWatcher, robotClientManager);
    }
}
