package com.gzc.just.play.last.war.robotclient.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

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
 *
 * <p>{@code RobotClientManager} 参数 SHALL 带 {@code @Lazy}：它字段注入 {@code MessageHandlerScanner}，
 * 而后者依赖聚合全部图入口的 {@code explicitHandlerCollection}，直接注入会形成
 * Spring 禁止的循环依赖（8.2c-8b 启动冒烟实证第二轮：{@code BeanCurrentlyInCreationException}）。
 */
@Configuration
public class RobotGraphEntryConfiguration {

    /** 构造本服图入口。 */
    @Bean
    public RobotProcessGraphEntry robotProcessGraphEntry(
            RobotClientProperties properties, NacosServiceWatcher nacosServiceWatcher,
            @Lazy RobotClientManager robotClientManager) {
        return new RobotProcessGraphEntry(properties, nacosServiceWatcher, robotClientManager);
    }
}
